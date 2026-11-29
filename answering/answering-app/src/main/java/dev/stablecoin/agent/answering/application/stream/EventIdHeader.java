package dev.stablecoin.agent.answering.application.stream;

import static java.nio.charset.StandardCharsets.UTF_8;
import static lombok.AccessLevel.PRIVATE;

import dev.stablecoin.agent.ingester.api.event.EventHeaders;
import lombok.NoArgsConstructor;
import java.util.UUID;
import org.apache.kafka.common.errors.SerializationException;
import org.apache.kafka.common.header.Headers;

/**
 * Reads a record's {@code X-Event-Id} (system design §3.1). A record without a usable event id can't be read as an
 * ingester event, so both failures are a {@link SerializationException}: the value deserializer's check and the
 * listener read the id through here, and the error handler dead-letters the record (#8 design D1).
 */
@NoArgsConstructor(access = PRIVATE)
public final class EventIdHeader {

    /**
     * @return the event id
     * @throws SerializationException when the header is missing or is not a UUID
     */
    public static UUID from(Headers headers) {
        var header = headers.lastHeader(EventHeaders.EVENT_ID);
        if (header == null || header.value() == null) {
            throw new SerializationException("Record has no " + EventHeaders.EVENT_ID + " header");
        }
        var text = new String(header.value(), UTF_8);
        try {
            return UUID.fromString(text);
        } catch (IllegalArgumentException ex) {
            throw new SerializationException(
                    "Record has an " + EventHeaders.EVENT_ID + " header that is not a UUID: " + text, ex);
        }
    }
}
