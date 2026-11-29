package dev.stablecoin.agent.ingester.infrastructure.messaging;

import static dev.stablecoin.agent.ingester.infrastructure.messaging.OutboxEventPublisher.EVENT_ID_CONTEXT_KEY;
import static java.nio.charset.StandardCharsets.UTF_8;
import static java.util.concurrent.TimeUnit.MILLISECONDS;

import dev.stablecoin.agent.ingester.api.event.EventHeaders;
import dev.stablecoin.agent.ingester.api.event.IngesterEvent;
import dev.stablecoin.agent.ingester.api.event.SourceFetchFailed;
import io.micrometer.core.instrument.MeterRegistry;
import io.namastack.outbox.annotation.OutboxHandler;
import io.namastack.outbox.handler.OutboxRecordMetadata;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import java.time.Clock;
import java.time.Duration;
import java.util.Objects;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeoutException;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

/**
 * Sends each outbox record to its event's topic (ADR 0022, #5 design D7). The send is synchronous: a failure, a
 * timeout or an interruption is rethrown, so namastack keeps the record and retries it without limit.
 *
 * <p>A record still failing {@code sca.outbox.stuck-after} after it was published is reported on every further
 * failure, whatever the cause: an error log and the {@value #STUCK_RECORDS_METRIC} counter (#6 design D4).
 */
@Slf4j
@Component
@RequiredArgsConstructor
class KafkaOutboxHandler {

    /** Counts failed attempts of records failing for longer than the stuck-record time, tagged by topic. */
    static final String STUCK_RECORDS_METRIC = "sca.outbox.records.stuck";

    private final KafkaTemplate<String, IngesterEvent> kafkaTemplate;
    private final OutboxDeliveryProperties delivery;
    private final Clock clock;
    private final MeterRegistry meterRegistry;

    /** The fixed id is stored on every outbox row, so pending rows stay routable if this method is renamed. */
    @OutboxHandler(id = "kafka")
    void handle(IngesterEvent event, OutboxRecordMetadata metadata) {
        var topic = topicOf(event);
        try {
            send(event, metadata, topic);
        } catch (RuntimeException ex) {
            reportIfStuck(metadata, topic);
            throw ex;
        }
    }

    private void send(IngesterEvent event, OutboxRecordMetadata metadata, String topic) {
        var key = metadata.getKey();
        var eventId = Objects.requireNonNull(
                metadata.getContext().get(EVENT_ID_CONTEXT_KEY),
                () -> "Outbox record " + metadata.getRecordId() + " has no event id in its context");
        var record = new ProducerRecord<String, IngesterEvent>(topic, null, key, event);
        record.headers().add(EventHeaders.EVENT_ID, eventId.getBytes(UTF_8));
        var description = event.getClass().getSimpleName() + " to topic " + topic + " with key " + key
                + " and event id " + eventId;
        try {
            kafkaTemplate.send(record).get(delivery.sendTimeout().toMillis(), MILLISECONDS);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new EventSendException("Interrupted while sending " + description, ex);
        } catch (ExecutionException | TimeoutException ex) {
            throw new EventSendException("Could not send " + description, ex);
        }
    }

    // Measured from publication: namastack keeps no first-failure time, and a record is first tried within a polling
    // interval of its commit (#6 design D4).
    private void reportIfStuck(OutboxRecordMetadata metadata, String topic) {
        var failingFor = Duration.between(metadata.getCreatedAt(), clock.instant());
        if (failingFor.compareTo(delivery.stuckAfter()) <= 0) {
            return;
        }
        meterRegistry.counter(STUCK_RECORDS_METRIC, "topic", topic).increment();
        log.error(
                "Outbox record {} with key {} for topic {} has been failing for {}, failure {}",
                metadata.getRecordId(),
                metadata.getKey(),
                topic,
                failingFor,
                metadata.getFailureCount() + 1);
    }

    private static String topicOf(IngesterEvent event) {
        return switch (event) {
            case SourceFetchFailed ignored -> SourceFetchFailed.TOPIC;
        };
    }
}
