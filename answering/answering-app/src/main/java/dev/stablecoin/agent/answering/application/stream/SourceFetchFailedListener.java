package dev.stablecoin.agent.answering.application.stream;

import dev.stablecoin.agent.answering.domain.handler.RecordInboxEventHandler;
import dev.stablecoin.agent.answering.domain.model.RecordInboxEventCommand;
import dev.stablecoin.agent.ingester.api.event.IngesterEvent;
import dev.stablecoin.agent.ingester.api.event.SourceFetchFailed;
import lombok.RequiredArgsConstructor;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.common.errors.SerializationException;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.support.serializer.DeserializationException;
import org.springframework.stereotype.Component;

/**
 * Records each {@code source.fetch-failed} event in the inbox, and does nothing else (system design §3.1). Loading
 * is driven later from the inbox.
 *
 * <p>A record with a value has already passed the event-id check in the value deserializer. kafka-clients never
 * calls the deserializer for a null value, so such a record is turned away here, as the same
 * {@link DeserializationException} the error handler dead-letters (#8 design D1).
 */
@Component
@RequiredArgsConstructor
class SourceFetchFailedListener {

    private final RecordInboxEventHandler recordInboxEventHandler;

    @KafkaListener(topics = SourceFetchFailed.TOPIC)
    void onEvent(ConsumerRecord<String, IngesterEvent> record) {
        if (record.value() == null) {
            throw poison(record, "has no value", null);
        }
        recordInboxEventHandler.handle(RecordInboxEventCommand.builder()
                .eventId(eventId(record))
                .topic(record.topic())
                .recordKey(record.key())
                .partition(record.partition())
                .offset(record.offset())
                .payload(record.value())
                .build());
    }

    private static UUID eventId(ConsumerRecord<String, IngesterEvent> record) {
        try {
            return EventIdHeader.from(record.headers());
        } catch (SerializationException ex) {
            throw poison(record, "has no usable event id", ex);
        }
    }

    private static DeserializationException poison(
            ConsumerRecord<String, IngesterEvent> record, String problem, Exception cause) {
        return new DeserializationException(
                "Record on " + record.topic() + "-" + record.partition() + " at offset " + record.offset() + " "
                        + problem,
                null,
                false,
                cause);
    }
}
