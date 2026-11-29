package dev.stablecoin.agent.ingester.infrastructure.messaging;

import static dev.stablecoin.agent.ingester.api.event.IngesterEventFixtures.SOME_SOURCE_FETCH_FAILED;
import static java.nio.charset.StandardCharsets.UTF_8;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.stablecoin.agent.ingester.FullContextIntegrationTest;
import dev.stablecoin.agent.ingester.KafkaTopicReader;
import dev.stablecoin.agent.ingester.api.event.EventHeaders;
import dev.stablecoin.agent.ingester.api.event.OfficialSource;
import dev.stablecoin.agent.ingester.api.event.SourceFetchFailed;
import dev.stablecoin.agent.ingester.domain.port.EventPublisher;
import tools.jackson.databind.json.JsonMapper;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.StreamSupport;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.common.header.Header;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.IllegalTransactionStateException;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * An event reaches Kafka only with the transaction that produced them, once per publish, with its key, event id and
 * type (spec ingester/event-publishing). Each test publishes for its own Official source and keeps only its key.
 */
class OutboxEventPublishingIT extends FullContextIntegrationTest {

    private static final String TYPE_ID_HEADER = "__TypeId__";

    @Autowired
    private EventPublisher eventPublisher;

    @Autowired
    private TransactionTemplate transactionTemplate;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private JsonMapper jsonMapper;

    private KafkaTopicReader topic;

    private SourceFetchFailed event;

    @BeforeEach
    void openTopicAndPickOfficialSource() {
        topic = KafkaTopicReader.fromEnd(KAFKA.getBootstrapServers(), SourceFetchFailed.TOPIC);
        event = SOME_SOURCE_FETCH_FAILED.toBuilder()
                .officialSource(new OfficialSource("test-" + UUID.randomUUID()))
                .build();
    }

    @AfterEach
    void closeTopic() {
        topic.close();
    }

    @Test
    void shouldDeliverCommittedPublishOnceWithKeyEventIdTypeAndPayload() {
        // given
        var key = event.officialSource().id();
        var expected = List.of(new Published(
                key, true, Set.of(EventHeaders.EVENT_ID, TYPE_ID_HEADER), SourceFetchFailed.class.getName(), event));

        // when
        transactionTemplate.executeWithoutResult(status -> eventPublisher.publish(event));

        // then
        topic.awaitRecords(key, 1);
        var actual = topic.recordsWithinBoundedWait(key).stream()
                .map(this::published)
                .toList();
        assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    }

    @Test
    void shouldLeaveNothingBehindWhenTransactionRollsBack() {
        // given
        var key = event.officialSource().id();
        var expected = new Leftovers(0, List.of());

        // when
        transactionTemplate.executeWithoutResult(status -> {
            eventPublisher.publish(event);
            status.setRollbackOnly();
        });

        // then
        var actual = new Leftovers(outboxRows(key), topic.recordsWithinBoundedWait(key));
        assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    }

    @Test
    void shouldFailWithoutTransactionAndStoreOrSendNothing() {
        // given
        var key = event.officialSource().id();
        var expected = new Leftovers(0, List.of());

        // when/then
        assertThatThrownBy(() -> eventPublisher.publish(event))
                .isInstanceOf(IllegalTransactionStateException.class)
                .hasMessageContaining("propagation 'mandatory'");
        var actual = new Leftovers(outboxRows(key), topic.recordsWithinBoundedWait(key));
        assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    }

    @Test
    void shouldGiveEachCommittedPublishItsOwnEventId() {
        // given
        var key = event.officialSource().id();

        // when
        transactionTemplate.executeWithoutResult(status -> eventPublisher.publish(event));
        transactionTemplate.executeWithoutResult(status -> eventPublisher.publish(event));

        // then
        var eventIds = topic.awaitRecords(key, 2).stream()
                .map(record -> header(record, EventHeaders.EVENT_ID))
                .toList();
        assertThat(eventIds).hasSize(2).doesNotHaveDuplicates();
    }

    private Published published(ConsumerRecord<String, byte[]> record) {
        var headerNames = StreamSupport.stream(record.headers().spliterator(), false)
                .map(Header::key)
                .collect(Collectors.toSet());
        return new Published(
                record.key(),
                isUuid(header(record, EventHeaders.EVENT_ID)),
                headerNames,
                header(record, TYPE_ID_HEADER),
                jsonMapper.readValue(record.value(), SourceFetchFailed.class));
    }

    private int outboxRows(String key) {
        var rows = jdbcTemplate.queryForObject(
                "SELECT count(*) FROM ingester_outbox_record WHERE record_key = ?", Integer.class, key);
        return rows == null ? 0 : rows;
    }

    private static String header(ConsumerRecord<String, byte[]> record, String name) {
        var header = record.headers().lastHeader(name);
        return header == null ? null : new String(header.value(), UTF_8);
    }

    private static boolean isUuid(String value) {
        try {
            return value != null && UUID.fromString(value).toString().equals(value);
        } catch (IllegalArgumentException ex) {
            return false;
        }
    }

    private record Published(
            String key, boolean eventIdIsUuid, Set<String> headerNames, String typeId, SourceFetchFailed value) {}

    private record Leftovers(int outboxRows, List<ConsumerRecord<String, byte[]>> records) {}
}
