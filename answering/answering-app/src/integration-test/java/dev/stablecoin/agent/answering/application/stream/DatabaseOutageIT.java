package dev.stablecoin.agent.answering.application.stream;

import static dev.stablecoin.agent.answering.ConsumerGroupDrain.awaitDrained;
import static dev.stablecoin.agent.answering.WireRecordProducer.send;
import static dev.stablecoin.agent.answering.WireRecordProducer.withKeyAndEventId;
import static dev.stablecoin.agent.ingester.api.event.IngesterEventFixtures.SOME_SOURCE_FETCH_FAILED;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import dev.stablecoin.agent.answering.DeadLetters;
import dev.stablecoin.agent.answering.DeadLetters.DeadLetter;
import dev.stablecoin.agent.answering.FreshDatabaseContext;
import dev.stablecoin.agent.answering.FullContextIntegrationTest;
import dev.stablecoin.agent.answering.InboxRows;
import dev.stablecoin.agent.answering.InboxRows.InboxRow;
import dev.stablecoin.agent.answering.OutagePostgres;
import dev.stablecoin.agent.ingester.api.event.SourceFetchFailed;
import dev.stablecoin.agent.ingester.api.event.WireFormatFixtures;
import io.micrometer.core.instrument.MeterRegistry;
import tools.jackson.databind.json.JsonMapper;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

/**
 * A record that arrives while Answering's database is unreachable waits on its partition and is retried, then is
 * recorded exactly once when the database returns, and is never dead-lettered (ticket AC3, #8 design D7).
 *
 * <p>The ticket says the database is paused; the test cuts its network through a Toxiproxy instead, because a paused
 * PostgreSQL hangs JDBC rather than failing it, so the retry path would never run. The application uses the proxied
 * address; the test reads through the direct one. The context has its own consumer group, so the record is handled
 * by the context whose database is cut, not by a cached one.
 */
class DatabaseOutageIT extends FullContextIntegrationTest {

    private static final Duration WAIT = Duration.ofSeconds(60);
    private static final String DEAD_LETTER_TOPIC = SourceFetchFailed.TOPIC + ".dlt";
    private static final int MIN_RETRIES = 3;

    @Test
    void shouldRecordEventOnceAfterDatabaseReturns() {
        // given
        var outage = OutagePostgres.get();
        var groupId = "answering-outage-" + UUID.randomUUID();
        try (var fresh = FreshDatabaseContext.startBehindProxy(
                outage,
                "spring.kafka.consumer.group-id=" + groupId,
                // Short waits, so several attempts fit in the outage; Hikari's floor is 250 ms.
                "sca.inbox.retry.initial-interval=200ms",
                "sca.inbox.retry.max-interval=1s",
                "spring.datasource.hikari.connection-timeout=1000",
                "spring.datasource.hikari.validation-timeout=500")) {
            var direct = new InboxRows(
                    new JdbcTemplate(new DriverManagerDataSource(
                            outage.directJdbcUrl(fresh.databaseName()), outage.username(), outage.password())),
                    fresh.context().getBean(JsonMapper.class));
            var meterRegistry = fresh.context().getBean(MeterRegistry.class);
            awaitSentinel(direct, "outage-sentinel-" + UUID.randomUUID());
            awaitDrained(KAFKA.getBootstrapServers(), SourceFetchFailed.TOPIC, groupId, WAIT);

            var key = "outage-it-" + UUID.randomUUID();
            var eventId = UUID.randomUUID();
            var retriedBefore = retried(meterRegistry);

            // when
            outage.cutOff();
            try {
                var metadata = send(KAFKA, withKeyAndEventId(WireFormatFixtures.sourceFetchFailed(), key, eventId));
                await().atMost(WAIT).until(() -> retried(meterRegistry) >= retriedBefore + MIN_RETRIES);
                assertThat(direct.byEventId(eventId)).isEmpty();

                // then
                outage.restore();
                var expectedRows = List.of(new InboxRow(
                        eventId,
                        SourceFetchFailed.TOPIC,
                        key,
                        "SourceFetchFailed",
                        metadata.partition(),
                        metadata.offset(),
                        SOME_SOURCE_FETCH_FAILED,
                        null));
                await().atMost(WAIT).until(() -> !direct.byEventId(eventId).isEmpty());
                awaitDrained(KAFKA.getBootstrapServers(), SourceFetchFailed.TOPIC, groupId, WAIT);
                var actual = new Outcome(
                        direct.byEventId(eventId),
                        DeadLetters.read(KAFKA.getBootstrapServers(), DEAD_LETTER_TOPIC, key, groupId));
                assertThat(actual)
                        .usingRecursiveComparison()
                        .ignoringFields("inboxRows.receivedAt")
                        .isEqualTo(new Outcome(expectedRows, List.of()));
            } finally {
                outage.restore();
            }
        }
    }

    /** Where the record went once the database was back: its inbox rows and its dead-letter copies. */
    private record Outcome(List<InboxRow> inboxRows, List<DeadLetter> deadLetters) {}

    private static void awaitSentinel(InboxRows direct, String key) {
        var sentinelId = UUID.randomUUID();
        send(KAFKA, withKeyAndEventId(WireFormatFixtures.sourceFetchFailed(), key, sentinelId));
        await().atMost(WAIT).until(() -> direct.byEventId(sentinelId).size() == 1);
    }

    private static double retried(MeterRegistry meterRegistry) {
        var counter = meterRegistry
                .find("sca.inbox.records.retried")
                .tag("topic", SourceFetchFailed.TOPIC)
                .counter();
        return counter == null ? 0.0 : counter.count();
    }
}
