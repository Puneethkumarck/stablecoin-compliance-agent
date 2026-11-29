package dev.stablecoin.agent.answering.application.stream;

import static dev.stablecoin.agent.answering.WireRecordProducer.send;
import static dev.stablecoin.agent.answering.WireRecordProducer.withHeader;
import static dev.stablecoin.agent.answering.WireRecordProducer.withKeyAndEventId;
import static dev.stablecoin.agent.ingester.api.event.IngesterEventFixtures.SOME_SOURCE_FETCH_FAILED;
import static java.nio.charset.StandardCharsets.UTF_8;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import dev.stablecoin.agent.answering.AnsweringApplication;
import dev.stablecoin.agent.answering.FullContextIntegrationTest;
import dev.stablecoin.agent.answering.InboxRows;
import dev.stablecoin.agent.answering.InboxRows.InboxRow;
import dev.stablecoin.agent.ingester.api.event.EventHeaders;
import dev.stablecoin.agent.ingester.api.event.SourceFetchFailed;
import dev.stablecoin.agent.ingester.api.event.WireFormatFixtures;
import dev.stablecoin.agent.ingester.api.event.WireRecord;
import tools.jackson.databind.json.JsonMapper;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.UUID;
import org.apache.kafka.clients.producer.RecordMetadata;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * The ingester's real wire format, replayed byte for byte, lands in {@code event_inbox} exactly once (design D8).
 * Every test except the replay uses its own key and event ids, and asserts only on those, so the other cached
 * contexts in the same consumer group can't affect it. A sentinel with the same key proves that the records before
 * it were handled, because records with one key stay in order on one partition.
 */
class SourceFetchFailedInboxIT extends FullContextIntegrationTest {

    // Room for a consumer-group rebalance when another cached context joins.
    private static final Duration WAIT = Duration.ofSeconds(30);
    private static final String TYPE_ID_HEADER = "__TypeId__";

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private JsonMapper jsonMapper;

    private InboxRows inboxRows;

    @BeforeEach
    void setUp() {
        inboxRows = new InboxRows(jdbcTemplate, jsonMapper);
    }

    @Test
    void shouldRecordWireFormatRecordOnce() {
        // given
        var wireRecord = WireFormatFixtures.sourceFetchFailed();
        var eventId = eventIdOf(wireRecord);

        // when
        var metadata = send(KAFKA, wireRecord);

        // then
        var expected = List.of(expectedRow(eventId, wireRecord.key(), metadata));
        await().atMost(WAIT)
                .untilAsserted(() -> assertThat(inboxRows.byEventId(eventId))
                        .usingRecursiveComparison()
                        .ignoringFields("receivedAt")
                        .isEqualTo(expected));
    }

    @Test
    void shouldSkipRedeliveredEventId() {
        // given
        var key = uniqueKey();
        var eventId = UUID.randomUUID();
        var wireRecord = withKeyAndEventId(WireFormatFixtures.sourceFetchFailed(), key, eventId);
        var firstDelivery = send(KAFKA, wireRecord);

        // when
        send(KAFKA, wireRecord);
        awaitSentinel(key);

        // then
        var expected = List.of(expectedRow(eventId, key, firstDelivery));
        assertThat(inboxRows.byEventId(eventId))
                .usingRecursiveComparison()
                .ignoringFields("receivedAt")
                .isEqualTo(expected);
    }

    // AnsweringApplication is outside every trusted package; HashMap is in java.util, which Spring Kafka always
    // trusts, so only the contract-type check can turn it away (design D2).
    @ParameterizedTest
    @ValueSource(classes = {AnsweringApplication.class, HashMap.class})
    void shouldNotRecordTypeOutsideContract(Class<?> typeHeader) {
        // given
        var key = uniqueKey();
        var eventId = UUID.randomUUID();
        var wireRecord = withHeader(
                withKeyAndEventId(WireFormatFixtures.sourceFetchFailed(), key, eventId),
                TYPE_ID_HEADER,
                typeHeader.getName());

        // when
        send(KAFKA, wireRecord);
        awaitSentinel(key);

        // then
        assertThat(inboxRows.byEventId(eventId)).isEmpty();
    }

    // Sends a valid record with the same key and waits for its row: every earlier record with that key is handled.
    private void awaitSentinel(String key) {
        var sentinelId = UUID.randomUUID();
        send(KAFKA, withKeyAndEventId(WireFormatFixtures.sourceFetchFailed(), key, sentinelId));
        await().atMost(WAIT).until(() -> inboxRows.byEventId(sentinelId).size() == 1);
    }

    private static InboxRow expectedRow(UUID eventId, String key, RecordMetadata metadata) {
        return new InboxRow(
                eventId,
                SourceFetchFailed.TOPIC,
                key,
                "SourceFetchFailed",
                metadata.partition(),
                metadata.offset(),
                SOME_SOURCE_FETCH_FAILED,
                null);
    }

    private static UUID eventIdOf(WireRecord wireRecord) {
        return UUID.fromString(new String(wireRecord.headers().get(EventHeaders.EVENT_ID), UTF_8));
    }

    private static String uniqueKey() {
        return "inbox-it-" + UUID.randomUUID();
    }
}
