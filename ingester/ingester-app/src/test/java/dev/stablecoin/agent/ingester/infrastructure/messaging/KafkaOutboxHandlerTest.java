package dev.stablecoin.agent.ingester.infrastructure.messaging;

import static dev.stablecoin.agent.ingester.api.event.IngesterEventFixtures.SOME_SOURCE_FETCH_FAILED;
import static dev.stablecoin.agent.ingester.infrastructure.messaging.OutboxEventPublisher.EVENT_ID_CONTEXT_KEY;
import static java.nio.charset.StandardCharsets.UTF_8;
import static java.util.concurrent.TimeUnit.MILLISECONDS;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;

import dev.stablecoin.agent.ingester.api.event.EventHeaders;
import dev.stablecoin.agent.ingester.api.event.IngesterEvent;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import io.namastack.outbox.handler.OutboxProcessingGroup;
import io.namastack.outbox.handler.OutboxRecordMetadata;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeoutException;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.common.KafkaException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.SendResult;

@ExtendWith({MockitoExtension.class, OutputCaptureExtension.class})
class KafkaOutboxHandlerTest {

    private static final String SOME_EVENT_ID = "3f0c2a7e-8b41-4d6a-9c55-1e2f3a4b5c6d";
    private static final Instant SOME_CREATED_AT = Instant.parse("2026-11-20T09:30:01Z");

    /** A send wait other than the 10 s production value, so the tests show the configured one is used. */
    private static final long SOME_SEND_TIMEOUT_SECONDS = 7;

    private static final OutboxDeliveryProperties SOME_DELIVERY =
            new OutboxDeliveryProperties(Duration.ofSeconds(SOME_SEND_TIMEOUT_SECONDS), Duration.ofMinutes(5));

    private static final OutboxRecordMetadata SOME_METADATA = metadata(Map.of(EVENT_ID_CONTEXT_KEY, SOME_EVENT_ID), 0);

    private static final String STUCK_LOG = "has been failing for";

    /** The stuck-record line for SOME_METADATA's record six minutes after it was published, at its eighth failure. */
    private static final String SOME_STUCK_LINE = "ERROR Outbox record some-record-id with key eu-cellar for topic"
            + " source.fetch-failed has been failing for PT6M, failure 8";

    private final SimpleMeterRegistry meterRegistry = new SimpleMeterRegistry();

    @Mock
    private KafkaTemplate<String, IngesterEvent> kafkaTemplate;

    @Mock
    private CompletableFuture<SendResult<String, IngesterEvent>> pendingSend;

    @AfterEach
    void clearInterruptFlag() {
        Thread.interrupted();
    }

    @Test
    void shouldSendRecordToEventTopicWithKeyAndEventIdHeader() {
        // given
        var expected = expectedRecord();
        given(kafkaTemplate.send(expected)).willReturn(CompletableFuture.completedFuture(null));

        // when
        handlerAt(SOME_CREATED_AT).handle(SOME_SOURCE_FETCH_FAILED, SOME_METADATA);

        // then
        then(kafkaTemplate).should().send(expected);
    }

    @Test
    void shouldRethrowWhenSendFails() {
        // given
        var failure = new KafkaException("Broker unavailable");
        given(kafkaTemplate.send(expectedRecord())).willReturn(CompletableFuture.failedFuture(failure));

        // when/then
        assertThatThrownBy(() -> handlerAt(SOME_CREATED_AT).handle(SOME_SOURCE_FETCH_FAILED, SOME_METADATA))
                .isInstanceOf(EventSendException.class)
                .hasMessage("Could not send SourceFetchFailed to topic source.fetch-failed with key eu-cellar"
                        + " and event id " + SOME_EVENT_ID)
                .cause()
                .isInstanceOf(ExecutionException.class)
                .hasCause(failure);
    }

    @Test
    void shouldRethrowAndKeepInterruptFlagWhenInterrupted() throws Exception {
        // given
        var interruption = new InterruptedException("Shutting down");
        given(kafkaTemplate.send(expectedRecord())).willReturn(pendingSend);
        given(pendingSend.get(SOME_SEND_TIMEOUT_SECONDS * 1000, MILLISECONDS)).willThrow(interruption);

        // when/then
        assertThatThrownBy(() -> handlerAt(SOME_CREATED_AT).handle(SOME_SOURCE_FETCH_FAILED, SOME_METADATA))
                .isInstanceOf(EventSendException.class)
                .hasMessage("Interrupted while sending SourceFetchFailed to topic source.fetch-failed with key"
                        + " eu-cellar and event id " + SOME_EVENT_ID)
                .hasCause(interruption);
        assertThat(Thread.currentThread().isInterrupted()).isTrue();
    }

    @Test
    void shouldRethrowWhenSendTimesOutAfterConfiguredWait() throws Exception {
        // given
        var timeout = new TimeoutException("No acknowledgement within 7 s");
        given(kafkaTemplate.send(expectedRecord())).willReturn(pendingSend);
        given(pendingSend.get(SOME_SEND_TIMEOUT_SECONDS * 1000, MILLISECONDS)).willThrow(timeout);

        // when/then
        assertThatThrownBy(() -> handlerAt(SOME_CREATED_AT).handle(SOME_SOURCE_FETCH_FAILED, SOME_METADATA))
                .isInstanceOf(EventSendException.class)
                .hasMessage("Could not send SourceFetchFailed to topic source.fetch-failed with key eu-cellar"
                        + " and event id " + SOME_EVENT_ID)
                .hasCause(timeout);
    }

    @Test
    void shouldNotReportStuckRecordWhenFailingForExactlyStuckTime(CapturedOutput output) {
        // given
        given(kafkaTemplate.send(expectedRecord()))
                .willReturn(CompletableFuture.failedFuture(new KafkaException("Broker unavailable")));
        var handler = handlerAt(SOME_CREATED_AT.plus(Duration.ofMinutes(5)));
        var expected = new FailureOutcome(EventSendException.class, 0.0, null);

        // when
        var thrown = catchThrowable(() -> handler.handle(SOME_SOURCE_FETCH_FAILED, SOME_METADATA));

        // then
        assertThat(outcome(thrown, output)).usingRecursiveComparison().isEqualTo(expected);
    }

    @Test
    void shouldReportStuckRecordWhenFailingLongerThanStuckTime(CapturedOutput output) {
        // given
        given(kafkaTemplate.send(expectedRecord()))
                .willReturn(CompletableFuture.failedFuture(new KafkaException("Broker unavailable")));
        var handler = handlerAt(SOME_CREATED_AT.plus(Duration.ofMinutes(6)));
        var metadata = metadata(Map.of(EVENT_ID_CONTEXT_KEY, SOME_EVENT_ID), 7);
        var expected = new FailureOutcome(EventSendException.class, 1.0, SOME_STUCK_LINE);

        // when
        var thrown = catchThrowable(() -> handler.handle(SOME_SOURCE_FETCH_FAILED, metadata));

        // then
        assertThat(outcome(thrown, output)).usingRecursiveComparison().isEqualTo(expected);
    }

    @Test
    void shouldReportStuckRecordWhenFailingBeforeTheSend(CapturedOutput output) {
        // given
        var handler = handlerAt(SOME_CREATED_AT.plus(Duration.ofMinutes(6)));
        var withoutEventId = metadata(Map.of(), 7);
        var expected = new FailureOutcome(NullPointerException.class, 1.0, SOME_STUCK_LINE);

        // when
        var thrown = catchThrowable(() -> handler.handle(SOME_SOURCE_FETCH_FAILED, withoutEventId));

        // then
        assertThat(outcome(thrown, output)).usingRecursiveComparison().isEqualTo(expected);
    }

    private KafkaOutboxHandler handlerAt(Instant now) {
        return new KafkaOutboxHandler(kafkaTemplate, SOME_DELIVERY, Clock.fixed(now, ZoneOffset.UTC), meterRegistry);
    }

    private FailureOutcome outcome(Throwable thrown, CapturedOutput output) {
        var counter = meterRegistry
                .find(KafkaOutboxHandler.STUCK_RECORDS_METRIC)
                .tag("topic", "source.fetch-failed")
                .counter();
        return new FailureOutcome(thrown.getClass(), counter == null ? 0.0 : counter.count(), stuckLine(output));
    }

    /** The stuck-record line as its level and message, without the logger's prefix; null when none was logged. */
    private static String stuckLine(CapturedOutput output) {
        return output.getAll()
                .lines()
                .filter(line -> line.contains(STUCK_LOG))
                .map(line -> (line.contains(" ERROR ") ? "ERROR " : "NOT-ERROR ")
                        + line.substring(line.indexOf("Outbox record")))
                .findFirst()
                .orElse(null);
    }

    private static OutboxRecordMetadata metadata(Map<String, String> context, int failureCount) {
        return new OutboxRecordMetadata(
                "eu-cellar",
                "kafka",
                SOME_CREATED_AT,
                context,
                failureCount,
                "some-record-id",
                OutboxProcessingGroup.DEFAULT);
    }

    private static ProducerRecord<String, IngesterEvent> expectedRecord() {
        var record = new ProducerRecord<String, IngesterEvent>(
                "source.fetch-failed", null, "eu-cellar", SOME_SOURCE_FETCH_FAILED);
        record.headers().add(EventHeaders.EVENT_ID, SOME_EVENT_ID.getBytes(UTF_8));
        return record;
    }

    private record FailureOutcome(Class<?> thrown, double stuckCount, String stuckLine) {}
}
