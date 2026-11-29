package dev.stablecoin.agent.ingester.infrastructure.messaging;

import static dev.stablecoin.agent.ingester.infrastructure.messaging.OutboxEventPublisher.EVENT_ID_CONTEXT_KEY;
import static java.nio.charset.StandardCharsets.UTF_8;
import static java.util.concurrent.TimeUnit.SECONDS;

import dev.stablecoin.agent.ingester.api.event.EventHeaders;
import dev.stablecoin.agent.ingester.api.event.IngesterEvent;
import dev.stablecoin.agent.ingester.api.event.SourceFetchFailed;
import io.namastack.outbox.annotation.OutboxHandler;
import io.namastack.outbox.handler.OutboxRecordMetadata;
import lombok.RequiredArgsConstructor;
import java.util.Objects;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeoutException;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

/**
 * Sends each outbox record to its event's topic (ADR 0022, design D7). The send is synchronous: a failure, a timeout
 * or an interruption is rethrown, so namastack keeps the record and retries it.
 */
@Component
@RequiredArgsConstructor
class KafkaOutboxHandler {

    private static final long SEND_TIMEOUT_SECONDS = 10;

    private final KafkaTemplate<String, IngesterEvent> kafkaTemplate;

    /** The fixed id is stored on every outbox row, so pending rows stay routable if this method is renamed. */
    @OutboxHandler(id = "kafka")
    void handle(IngesterEvent event, OutboxRecordMetadata metadata) {
        var topic = topicOf(event);
        var key = metadata.getKey();
        var eventId = Objects.requireNonNull(
                metadata.getContext().get(EVENT_ID_CONTEXT_KEY),
                () -> "Outbox record " + metadata.getRecordId() + " has no event id in its context");
        var record = new ProducerRecord<String, IngesterEvent>(topic, null, key, event);
        record.headers().add(EventHeaders.EVENT_ID, eventId.getBytes(UTF_8));
        var description = event.getClass().getSimpleName() + " to topic " + topic + " with key " + key
                + " and event id " + eventId;
        try {
            kafkaTemplate.send(record).get(SEND_TIMEOUT_SECONDS, SECONDS);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new EventSendException("Interrupted while sending " + description, ex);
        } catch (ExecutionException | TimeoutException ex) {
            throw new EventSendException("Could not send " + description, ex);
        }
    }

    private static String topicOf(IngesterEvent event) {
        return switch (event) {
            case SourceFetchFailed ignored -> SourceFetchFailed.TOPIC;
        };
    }
}
