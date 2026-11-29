package dev.stablecoin.agent.ingester.infrastructure.messaging;

import static dev.stablecoin.agent.ingester.infrastructure.messaging.KafkaOutboxHandler.STUCK_RECORDS_METRIC;
import static dev.stablecoin.agent.ingester.infrastructure.messaging.OutboxOutage.uniqueEvent;
import static org.assertj.core.api.Assertions.assertThat;

import dev.stablecoin.agent.ingester.api.event.OfficialSource;
import dev.stablecoin.agent.ingester.api.event.SourceFetchFailed;
import io.micrometer.core.instrument.MeterRegistry;
import tools.jackson.databind.json.JsonMapper;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

/**
 * Kafka is cut off without its address changing, and the outbox neither loses nor reorders a record (system design
 * §3.1, #6 design D7). Each test runs on its own database, so its rows are seen by no other context's poller.
 */
@ExtendWith(OutputCaptureExtension.class)
class OutboxKafkaOutageIT {

    private static final int ARCPAY_RETRY_LIMIT = 5;
    private static final String STUCK_LOG = "has been failing for";

    @Test
    void shouldDeliverOnceWhenKafkaReturnsAfterMoreThanFiveFailures(CapturedOutput output) {
        // given
        var event = uniqueEvent("Connection timed out after 30 s");
        var key = event.officialSource().id();
        var expected = new Recovery(1, 0.0, false);

        // when
        Recovery actual;
        try (var outage = OutboxOutage.start("sca.outbox.stuck-after=1h")) {
            outage.cutOff();
            outage.publish(event);
            outage.awaitRows(key, rows -> rows.size() == 1 && rows.getFirst().failureCount() > ARCPAY_RETRY_LIMIT);
            outage.restore();
            outage.topic().awaitRecords(key, 1);
            var received = outage.topic().recordsWithinBoundedWait(key).size();
            actual = new Recovery(received, stuckCount(outage), output.getAll().contains(STUCK_LOG));
        }

        // then
        assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    }

    @Test
    void shouldHoldLaterRecordWithSameKeyBehindFailingRecord() {
        // given
        var officialSource = new OfficialSource("test-" + UUID.randomUUID());
        var first = uniqueEvent(officialSource, "first");
        var second = uniqueEvent(officialSource, "second");
        var key = officialSource.id();
        var expected = new Ordering("NEW", 0, List.of("first", "second"));

        // when
        Ordering actual;
        try (var outage = OutboxOutage.start("sca.outbox.stuck-after=1h")) {
            outage.cutOff();
            outage.publish(first);
            outage.publish(second);
            var held = outage.awaitRows(
                            key, rows -> rows.size() == 2 && rows.getFirst().failureCount() >= 3)
                    .get(1);
            outage.restore();
            var jsonMapper = outage.fresh().context().getBean(JsonMapper.class);
            outage.topic().awaitRecords(key, 2);
            var reasons = outage.topic().recordsWithinBoundedWait(key).stream()
                    .map(record -> jsonMapper
                            .readValue(record.value(), SourceFetchFailed.class)
                            .reason())
                    .toList();
            actual = new Ordering(held.status(), held.failureCount(), reasons);
        }

        // then
        assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    }

    private static double stuckCount(OutboxOutage outage) {
        var counter = outage.fresh()
                .context()
                .getBean(MeterRegistry.class)
                .find(STUCK_RECORDS_METRIC)
                .tag("topic", SourceFetchFailed.TOPIC)
                .counter();
        return counter == null ? 0.0 : counter.count();
    }

    private record Recovery(int recordsReceived, double stuckCount, boolean stuckLogged) {}

    private record Ordering(String heldStatus, int heldFailureCount, List<String> reasonsInArrivalOrder) {}
}
