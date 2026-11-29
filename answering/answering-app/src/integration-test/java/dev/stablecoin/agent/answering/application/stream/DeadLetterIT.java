package dev.stablecoin.agent.answering.application.stream;

import static dev.stablecoin.agent.answering.ConsumerGroupDrain.awaitDrained;
import static dev.stablecoin.agent.answering.WireRecordProducer.send;
import static dev.stablecoin.agent.answering.WireRecordProducer.withHeader;
import static dev.stablecoin.agent.answering.WireRecordProducer.withKeyAndEventId;
import static dev.stablecoin.agent.answering.WireRecordProducer.withValue;
import static dev.stablecoin.agent.answering.WireRecordProducer.withoutHeader;
import static java.nio.charset.StandardCharsets.UTF_8;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import dev.stablecoin.agent.answering.DeadLetters;
import dev.stablecoin.agent.answering.DeadLetters.DeadLetter;
import dev.stablecoin.agent.answering.FreshDatabaseContext;
import dev.stablecoin.agent.answering.FullContextIntegrationTest;
import dev.stablecoin.agent.answering.InboxRows;
import dev.stablecoin.agent.answering.InboxRows.InboxRow;
import dev.stablecoin.agent.ingester.api.event.EventHeaders;
import dev.stablecoin.agent.ingester.api.event.SourceFetchFailed;
import dev.stablecoin.agent.ingester.api.event.WireFormatFixtures;
import dev.stablecoin.agent.ingester.api.event.WireRecord;
import io.micrometer.core.instrument.MeterRegistry;
import tools.jackson.databind.json.JsonMapper;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.function.BiFunction;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Each kind of poison record lands on {@code source.fetch-failed.dlt} as it was sent, is counted once, records
 * nothing, and doesn't hold up the next record with its key (ticket AC1 and AC2, #8 design D7).
 *
 * <p>The cached contexts consume in group {@code answering} too, so a record sent here may be handled by one this
 * test can't see. The work is therefore pinned to a context with its own group, and only the dead-letter copies that
 * group made are read. That group starts from the earliest offset on every partition, so it is drained before the
 * counter is read; JUnit runs these one at a time, so no other poison record arrives in between.
 */
class DeadLetterIT extends FullContextIntegrationTest {

    private static final Duration WAIT = Duration.ofSeconds(60);
    private static final String DEAD_LETTER_TOPIC = SourceFetchFailed.TOPIC + ".dlt";
    private static final byte[] NOT_JSON = "not an ingester event".getBytes(UTF_8);
    private static final String NOT_A_UUID = "not-a-uuid";

    private static String groupId;
    private static FreshDatabaseContext fresh;
    private static InboxRows inboxRows;
    private static MeterRegistry meterRegistry;

    @BeforeAll
    static void startContext() {
        groupId = "answering-dead-letter-" + UUID.randomUUID();
        fresh = FreshDatabaseContext.start("spring.kafka.consumer.group-id=" + groupId);
        inboxRows = new InboxRows(
                fresh.context().getBean(JdbcTemplate.class), fresh.context().getBean(JsonMapper.class));
        meterRegistry = fresh.context().getBean(MeterRegistry.class);
    }

    @AfterAll
    static void closeContext() {
        fresh.close();
    }

    @ParameterizedTest
    @EnumSource(PoisonKind.class)
    void shouldDeadLetterPoisonRecordAndHandleNextOne(PoisonKind kind) {
        // given
        awaitDrained(KAFKA.getBootstrapServers(), SourceFetchFailed.TOPIC, groupId, WAIT);
        var deadLetteredBefore = deadLettered();
        var key = "dead-letter-it-" + UUID.randomUUID();
        var eventId = UUID.randomUUID();
        var poison = kind.record(key, eventId);
        var expected =
                new Outcome(List.of(new DeadLetter(key, poison.value(), kind.eventIdHeader(eventId))), List.of(), 1);

        // when
        send(KAFKA, poison);
        var sentinelId = UUID.randomUUID();
        send(KAFKA, withKeyAndEventId(WireFormatFixtures.sourceFetchFailed(), key, sentinelId));
        await().atMost(WAIT).until(() -> inboxRows.byEventId(sentinelId).size() == 1);
        awaitDrained(KAFKA.getBootstrapServers(), SourceFetchFailed.TOPIC, groupId, WAIT);

        // then
        var actual = new Outcome(
                DeadLetters.read(KAFKA.getBootstrapServers(), DEAD_LETTER_TOPIC, key, groupId),
                inboxRows.byEventId(eventId),
                deadLettered() - deadLetteredBefore);
        assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    }

    private static double deadLettered() {
        var counter = meterRegistry
                .find("sca.inbox.records.dead-lettered")
                .tag("topic", SourceFetchFailed.TOPIC)
                .counter();
        return counter == null ? 0.0 : counter.count();
    }

    /** Where a poison record went: its dead-letter copies, its inbox rows, and how far the counter rose. */
    private record Outcome(List<DeadLetter> deadLetters, List<InboxRow> inboxRows, double deadLetteredRise) {}

    /** The four kinds of record that can't be read as an ingester event (#8 design D1). */
    enum PoisonKind {
        UNDESERIALIZABLE_VALUE((record, eventId) -> withValue(record, NOT_JSON)),
        NULL_VALUE((record, eventId) -> withValue(record, null)),
        MISSING_EVENT_ID((record, eventId) -> withoutHeader(record, EventHeaders.EVENT_ID)),
        NON_UUID_EVENT_ID((record, eventId) -> withHeader(record, EventHeaders.EVENT_ID, NOT_A_UUID));

        private final BiFunction<WireRecord, UUID, WireRecord> spoil;

        PoisonKind(BiFunction<WireRecord, UUID, WireRecord> spoil) {
            this.spoil = spoil;
        }

        WireRecord record(String key, UUID eventId) {
            return spoil.apply(withKeyAndEventId(WireFormatFixtures.sourceFetchFailed(), key, eventId), eventId);
        }

        String eventIdHeader(UUID eventId) {
            return switch (this) {
                case MISSING_EVENT_ID -> null;
                case NON_UUID_EVENT_ID -> NOT_A_UUID;
                default -> eventId.toString();
            };
        }
    }
}
