package dev.stablecoin.agent.answering;

import static java.nio.charset.StandardCharsets.UTF_8;
import static lombok.AccessLevel.PRIVATE;

import dev.stablecoin.agent.ingester.api.event.EventHeaders;
import dev.stablecoin.agent.ingester.api.event.WireRecord;
import lombok.NoArgsConstructor;
import lombok.SneakyThrows;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import org.apache.kafka.clients.producer.KafkaProducer;
import org.apache.kafka.clients.producer.ProducerConfig;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.clients.producer.RecordMetadata;
import org.apache.kafka.common.serialization.ByteArraySerializer;
import org.apache.kafka.common.serialization.StringSerializer;
import org.testcontainers.kafka.KafkaContainer;

/**
 * Sends a {@link WireRecord} exactly as given: its key, every header and its value bytes, with no serializer of ours
 * in between, so Answering receives what the ingester would send (design D8).
 */
@NoArgsConstructor(access = PRIVATE)
public final class WireRecordProducer {

    private static final long SEND_TIMEOUT_SECONDS = 10;

    /** Sends the record and returns where Kafka stored it. */
    @SneakyThrows
    public static RecordMetadata send(KafkaContainer kafka, WireRecord wireRecord) {
        var config = Map.<String, Object>of(
                ProducerConfig.BOOTSTRAP_SERVERS_CONFIG, kafka.getBootstrapServers(),
                ProducerConfig.KEY_SERIALIZER_CLASS_CONFIG, StringSerializer.class,
                ProducerConfig.VALUE_SERIALIZER_CLASS_CONFIG, ByteArraySerializer.class);
        try (var producer = new KafkaProducer<String, byte[]>(config)) {
            var record = new ProducerRecord<>(wireRecord.topic(), wireRecord.key(), wireRecord.value());
            wireRecord.headers().forEach((name, value) -> record.headers().add(name, value));
            return producer.send(record).get(SEND_TIMEOUT_SECONDS, TimeUnit.SECONDS);
        }
    }

    /** The same record under another key and event id, so that a test's records reach no other test's rows. */
    public static WireRecord withKeyAndEventId(WireRecord wireRecord, String key, UUID eventId) {
        return withHeader(
                new WireRecord(wireRecord.topic(), key, wireRecord.headers(), wireRecord.value()),
                EventHeaders.EVENT_ID,
                eventId.toString());
    }

    /** The same record without that header. */
    public static WireRecord withoutHeader(WireRecord wireRecord, String name) {
        var headers = new HashMap<>(wireRecord.headers());
        headers.remove(name);
        return new WireRecord(wireRecord.topic(), wireRecord.key(), Map.copyOf(headers), wireRecord.value());
    }

    /** The same key and headers with other value bytes, or with no value at all when {@code value} is null. */
    public static WireRecord withValue(WireRecord wireRecord, byte[] value) {
        return new WireRecord(wireRecord.topic(), wireRecord.key(), wireRecord.headers(), value);
    }

    /** The same record with one header replaced. */
    public static WireRecord withHeader(WireRecord wireRecord, String name, String value) {
        var headers = new HashMap<>(wireRecord.headers());
        headers.put(name, value.getBytes(UTF_8));
        return new WireRecord(wireRecord.topic(), wireRecord.key(), Map.copyOf(headers), wireRecord.value());
    }
}
