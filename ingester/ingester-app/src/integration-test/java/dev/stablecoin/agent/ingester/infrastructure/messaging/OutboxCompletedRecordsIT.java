package dev.stablecoin.agent.ingester.infrastructure.messaging;

import static dev.stablecoin.agent.ingester.api.event.IngesterEventFixtures.SOME_SOURCE_FETCH_FAILED;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import dev.stablecoin.agent.ingester.FreshDatabaseContext;
import dev.stablecoin.agent.ingester.KafkaTopicReader;
import dev.stablecoin.agent.ingester.api.event.OfficialSource;
import dev.stablecoin.agent.ingester.api.event.SourceFetchFailed;
import dev.stablecoin.agent.ingester.domain.port.EventPublisher;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Completed outbox rows are deleted by default and kept when configured (design D11). Each test reads outbox rows, so
 * it runs on its own database, where no other context's poller can drain them (design D12).
 */
class OutboxCompletedRecordsIT {

    private static final Duration COMPLETION_TIMEOUT = Duration.ofSeconds(10);

    @Test
    void shouldDeleteCompletedRowByDefault() {
        // given
        var expected = List.<String>of();

        // when
        List<String> actual;
        try (var fresh = FreshDatabaseContext.start()) {
            var key = publishAndAwaitRecord(fresh);
            actual = awaitStatuses(fresh, key, expected);
        }

        // then
        assertThat(actual).isEqualTo(expected);
    }

    @Test
    void shouldKeepCompletedRowWhenConfigured() {
        // given
        var expected = List.of("COMPLETED");

        // when
        List<String> actual;
        try (var fresh = FreshDatabaseContext.start("namastack.outbox.processing.delete-completed-records=false")) {
            var key = publishAndAwaitRecord(fresh);
            actual = awaitStatuses(fresh, key, expected);
        }

        // then
        assertThat(actual).isEqualTo(expected);
    }

    private static String publishAndAwaitRecord(FreshDatabaseContext fresh) {
        var event = SOME_SOURCE_FETCH_FAILED.toBuilder()
                .officialSource(new OfficialSource("test-" + UUID.randomUUID()))
                .build();
        var key = event.officialSource().id();
        var bootstrapServers = fresh.context().getEnvironment().getRequiredProperty("spring.kafka.bootstrap-servers");
        try (var topic = KafkaTopicReader.fromEnd(bootstrapServers, SourceFetchFailed.TOPIC)) {
            var publisher = fresh.context().getBean(EventPublisher.class);
            fresh.context().getBean(TransactionTemplate.class).executeWithoutResult(status -> publisher.publish(event));
            topic.awaitRecords(key, 1);
        }
        return key;
    }

    // The row is completed just after the send returns, so it is awaited until it settles or the time runs out.
    private static List<String> awaitStatuses(FreshDatabaseContext fresh, String key, List<String> expected) {
        var jdbcTemplate = fresh.context().getBean(JdbcTemplate.class);
        await().atMost(COMPLETION_TIMEOUT).until(() -> statuses(jdbcTemplate, key), expected::equals);
        return statuses(jdbcTemplate, key);
    }

    private static List<String> statuses(JdbcTemplate jdbcTemplate, String key) {
        return jdbcTemplate.queryForList(
                "SELECT status FROM ingester_outbox_record WHERE record_key = ?", String.class, key);
    }
}
