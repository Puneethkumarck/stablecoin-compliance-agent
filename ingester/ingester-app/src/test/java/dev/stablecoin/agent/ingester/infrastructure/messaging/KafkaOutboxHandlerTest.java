package dev.stablecoin.agent.ingester.infrastructure.messaging;

import static dev.stablecoin.agent.ingester.api.event.IngesterEventFixtures.SOME_SOURCE_FETCH_FAILED;
import static dev.stablecoin.agent.ingester.infrastructure.messaging.OutboxEventPublisher.EVENT_ID_CONTEXT_KEY;
import static java.nio.charset.StandardCharsets.UTF_8;
import static java.util.concurrent.TimeUnit.SECONDS;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;

import dev.stablecoin.agent.ingester.api.event.EventHeaders;
import dev.stablecoin.agent.ingester.api.event.IngesterEvent;
import io.namastack.outbox.handler.OutboxProcessingGroup;
import io.namastack.outbox.handler.OutboxRecordMetadata;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeoutException;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.common.KafkaException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.SendResult;

@ExtendWith(MockitoExtension.class)
class KafkaOutboxHandlerTest {

    private static final String SOME_EVENT_ID = "3f0c2a7e-8b41-4d6a-9c55-1e2f3a4b5c6d";

    private static final OutboxRecordMetadata SOME_METADATA = new OutboxRecordMetadata(
            "eu-cellar",
            "kafka",
            Instant.parse("2026-11-20T09:30:01Z"),
            Map.of(EVENT_ID_CONTEXT_KEY, SOME_EVENT_ID),
            0,
            "some-record-id",
            OutboxProcessingGroup.DEFAULT);

    @Mock
    private KafkaTemplate<String, IngesterEvent> kafkaTemplate;

    @Mock
    private CompletableFuture<SendResult<String, IngesterEvent>> pendingSend;

    @InjectMocks
    private KafkaOutboxHandler handler;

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
        handler.handle(SOME_SOURCE_FETCH_FAILED, SOME_METADATA);

        // then
        then(kafkaTemplate).should().send(expected);
    }

    @Test
    void shouldRethrowWhenSendFails() {
        // given
        var failure = new KafkaException("Broker unavailable");
        given(kafkaTemplate.send(expectedRecord())).willReturn(CompletableFuture.failedFuture(failure));

        // when/then
        assertThatThrownBy(() -> handler.handle(SOME_SOURCE_FETCH_FAILED, SOME_METADATA))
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
        given(pendingSend.get(10, SECONDS)).willThrow(interruption);

        // when/then
        assertThatThrownBy(() -> handler.handle(SOME_SOURCE_FETCH_FAILED, SOME_METADATA))
                .isInstanceOf(EventSendException.class)
                .hasMessage("Interrupted while sending SourceFetchFailed to topic source.fetch-failed with key"
                        + " eu-cellar and event id " + SOME_EVENT_ID)
                .hasCause(interruption);
        assertThat(Thread.currentThread().isInterrupted()).isTrue();
    }

    @Test
    void shouldRethrowWhenSendTimesOut() throws Exception {
        // given
        var timeout = new TimeoutException("No acknowledgement within 10 s");
        given(kafkaTemplate.send(expectedRecord())).willReturn(pendingSend);
        given(pendingSend.get(10, SECONDS)).willThrow(timeout);

        // when/then
        assertThatThrownBy(() -> handler.handle(SOME_SOURCE_FETCH_FAILED, SOME_METADATA))
                .isInstanceOf(EventSendException.class)
                .hasMessage("Could not send SourceFetchFailed to topic source.fetch-failed with key eu-cellar"
                        + " and event id " + SOME_EVENT_ID)
                .hasCause(timeout);
    }

    private static ProducerRecord<String, IngesterEvent> expectedRecord() {
        var record = new ProducerRecord<String, IngesterEvent>(
                "source.fetch-failed", null, "eu-cellar", SOME_SOURCE_FETCH_FAILED);
        record.headers().add(EventHeaders.EVENT_ID, SOME_EVENT_ID.getBytes(UTF_8));
        return record;
    }
}
