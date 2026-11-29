package dev.stablecoin.agent.answering.application.stream;

import static dev.stablecoin.agent.answering.WireRecordProducer.send;
import static dev.stablecoin.agent.answering.WireRecordProducer.withKeyAndEventId;
import static dev.stablecoin.agent.ingester.api.event.IngesterEventFixtures.SOME_SOURCE_FETCH_FAILED;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import dev.stablecoin.agent.answering.FreshDatabaseContext;
import dev.stablecoin.agent.answering.FullContextIntegrationTest;
import dev.stablecoin.agent.answering.InboxRows;
import dev.stablecoin.agent.answering.InboxRows.InboxRow;
import dev.stablecoin.agent.ingester.api.event.SourceFetchFailed;
import dev.stablecoin.agent.ingester.api.event.WireFormatFixtures;
import tools.jackson.databind.json.JsonMapper;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * A consumer group with no committed offsets starts from the earliest one, so events published before Answering first
 * started are recorded too (design D3, D8). The record is produced before a context with a new group exists, on a
 * database no other context writes to. The shared contexts also record it in their own database, which is harmless.
 */
class SourceFetchFailedEarliestOffsetIT extends FullContextIntegrationTest {

    private static final Duration WAIT = Duration.ofSeconds(60);

    @Test
    void shouldRecordEventProducedBeforeGroupFirstJoins() {
        // given
        var eventId = UUID.randomUUID();
        var key = "earliest-it-" + eventId;
        var metadata = send(KAFKA, withKeyAndEventId(WireFormatFixtures.sourceFetchFailed(), key, eventId));
        var expected = List.of(new InboxRow(
                eventId,
                SourceFetchFailed.TOPIC,
                key,
                "SourceFetchFailed",
                metadata.partition(),
                metadata.offset(),
                SOME_SOURCE_FETCH_FAILED,
                null));

        // when
        try (var fresh = FreshDatabaseContext.start("spring.kafka.consumer.group-id=answering-fresh-" + eventId)) {
            var inboxRows = new InboxRows(
                    fresh.context().getBean(JdbcTemplate.class), fresh.context().getBean(JsonMapper.class));

            // then
            await().atMost(WAIT)
                    .untilAsserted(() -> assertThat(inboxRows.byEventId(eventId))
                            .usingRecursiveComparison()
                            .ignoringFields("receivedAt")
                            .isEqualTo(expected));
        }
    }
}
