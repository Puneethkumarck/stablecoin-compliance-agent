package dev.stablecoin.agent.ingester.infrastructure.messaging;

import static dev.stablecoin.agent.ingester.infrastructure.messaging.KafkaOutboxHandler.STUCK_RECORDS_METRIC;
import static dev.stablecoin.agent.ingester.infrastructure.messaging.OutboxOutage.ROW_TIMEOUT;
import static dev.stablecoin.agent.ingester.infrastructure.messaging.OutboxOutage.uniqueEvent;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import dev.stablecoin.agent.ingester.api.event.SourceFetchFailed;
import io.micrometer.core.instrument.MeterRegistry;
import java.time.Duration;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

/** A record failing past the stuck-record time raises the counter and an error log (#6 design D4, D7). */
@ExtendWith(OutputCaptureExtension.class)
class OutboxStuckRecordIT {

    @Test
    void shouldRaiseMetricAndErrorLogWhenRecordFailsPastStuckTime(CapturedOutput output) {
        // given
        var event = uniqueEvent("Connection timed out after 30 s");
        var key = event.officialSource().id();

        // when
        StuckReport actual;
        String recordId;
        try (var outage = OutboxOutage.start("sca.outbox.stuck-after=1s")) {
            outage.cutOff();
            outage.publish(event);
            recordId =
                    outage.awaitRows(key, rows -> rows.size() == 1).getFirst().id();
            var meterRegistry = outage.fresh().context().getBean(MeterRegistry.class);
            await().atMost(ROW_TIMEOUT).pollInterval(Duration.ofMillis(100)).until(() -> stuckCount(meterRegistry) > 0);
            var errorLine = Pattern.compile("ERROR .*Outbox record " + Pattern.quote(recordId) + " with key "
                    + Pattern.quote(key) + " for topic " + SourceFetchFailed.TOPIC
                    + " has been failing for PT\\S+, failure \\d+");
            actual = new StuckReport(
                    stuckCount(meterRegistry) > 0,
                    errorLine.matcher(output.getAll()).find());
        }

        // then
        assertThat(actual).usingRecursiveComparison().isEqualTo(new StuckReport(true, true));
    }

    private static double stuckCount(MeterRegistry meterRegistry) {
        var counter = meterRegistry
                .find(STUCK_RECORDS_METRIC)
                .tag("topic", SourceFetchFailed.TOPIC)
                .counter();
        return counter == null ? 0.0 : counter.count();
    }

    private record StuckReport(boolean counted, boolean loggedAtError) {}
}
