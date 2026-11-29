package dev.stablecoin.agent.answering.application.config;

import dev.stablecoin.agent.answering.application.stream.EventIdHeader;
import dev.stablecoin.agent.ingester.api.event.IngesterEvent;
import java.util.Map;
import org.apache.kafka.common.errors.SerializationException;
import org.apache.kafka.common.header.Headers;
import org.apache.kafka.common.serialization.Deserializer;

/**
 * Checks a record's {@code X-Event-Id} before its value is deserialized (#8 design D1). Inside an
 * {@code ErrorHandlingDeserializer}, a missing or non-UUID header then fails exactly like a bad value: as a
 * deserialization failure that keeps the original value bytes for the dead-letter copy.
 */
final class EventIdCheckingDeserializer implements Deserializer<IngesterEvent> {

    private final Deserializer<IngesterEvent> delegate;

    EventIdCheckingDeserializer(Deserializer<IngesterEvent> delegate) {
        this.delegate = delegate;
    }

    @Override
    public void configure(Map<String, ?> configs, boolean isKey) {
        delegate.configure(configs, isKey);
    }

    /** Kafka always passes headers for a value, and the check needs them. */
    @Override
    public IngesterEvent deserialize(String topic, byte[] data) {
        throw new SerializationException("Record on " + topic + " has no headers to read the event id from");
    }

    @Override
    public IngesterEvent deserialize(String topic, Headers headers, byte[] data) {
        EventIdHeader.from(headers);
        return delegate.deserialize(topic, headers, data);
    }

    @Override
    public void close() {
        delegate.close();
    }
}
