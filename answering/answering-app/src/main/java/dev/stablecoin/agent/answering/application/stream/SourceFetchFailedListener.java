package dev.stablecoin.agent.answering.application.stream;

import static java.nio.charset.StandardCharsets.UTF_8;

import dev.stablecoin.agent.answering.domain.handler.RecordInboxEventHandler;
import dev.stablecoin.agent.answering.domain.model.RecordInboxEventCommand;
import dev.stablecoin.agent.ingester.api.event.EventHeaders;
import dev.stablecoin.agent.ingester.api.event.IngesterEvent;
import dev.stablecoin.agent.ingester.api.event.SourceFetchFailed;
import lombok.RequiredArgsConstructor;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/**
 * Records each {@code source.fetch-failed} event in the inbox, and does nothing else (system design §3.1). Loading
 * is driven later from the inbox. A missing or malformed {@code X-Event-Id} throws; #8 sends such records to the
 * dead-letter topic.
 */
@Component
@RequiredArgsConstructor
class SourceFetchFailedListener {

    private final RecordInboxEventHandler recordInboxEventHandler;

    @KafkaListener(topics = SourceFetchFailed.TOPIC)
    void onEvent(ConsumerRecord<String, IngesterEvent> record) {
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
        var header = record.headers().lastHeader(EventHeaders.EVENT_ID);
        if (header == null) {
            throw new IllegalArgumentException("Record on " + record.topic() + " at offset " + record.offset()
                    + " has no " + EventHeaders.EVENT_ID + " header");
        }
        return UUID.fromString(new String(header.value(), UTF_8));
    }
}
