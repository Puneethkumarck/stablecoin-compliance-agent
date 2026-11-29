package dev.stablecoin.agent.answering;

import static java.nio.charset.StandardCharsets.UTF_8;
import static lombok.AccessLevel.PRIVATE;

import dev.stablecoin.agent.ingester.api.event.EventHeaders;
import lombok.NoArgsConstructor;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.common.TopicPartition;
import org.apache.kafka.common.header.Headers;
import org.apache.kafka.common.serialization.ByteArrayDeserializer;
import org.apache.kafka.common.serialization.StringDeserializer;

/**
 * Reads what landed on a dead-letter topic, from the earliest offset up to the end offsets as they stand when the
 * read starts (#8 design D7). Several contexts dead-letter the same records, so only the copies one consumer group
 * made are returned, by Spring Kafka's {@code kafka_dlt-original-consumer-group} header.
 */
@NoArgsConstructor(access = PRIVATE)
public final class DeadLetters {

    /** Spring Kafka's {@code KafkaHeaders.DLT_ORIGINAL_CONSUMER_GROUP}. */
    public static final String ORIGINAL_CONSUMER_GROUP = "kafka_dlt-original-consumer-group";

    private static final Duration POLL = Duration.ofMillis(200);
    private static final Duration READ_TIMEOUT = Duration.ofSeconds(30);

    /** The copies with that key that the given group made, oldest first. */
    public static List<DeadLetter> read(String bootstrapServers, String topic, String key, String groupId) {
        var config = Map.<String, Object>of(
                ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG,
                bootstrapServers,
                ConsumerConfig.GROUP_ID_CONFIG,
                "dead-letter-reader-" + UUID.randomUUID(),
                ConsumerConfig.ENABLE_AUTO_COMMIT_CONFIG,
                false,
                ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG,
                StringDeserializer.class,
                ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG,
                ByteArrayDeserializer.class);
        try (var consumer = new KafkaConsumer<String, byte[]>(config)) {
            var partitions = consumer.partitionsFor(topic, READ_TIMEOUT).stream()
                    .map(info -> new TopicPartition(topic, info.partition()))
                    .toList();
            consumer.assign(partitions);
            consumer.seekToBeginning(partitions);
            var endOffsets = consumer.endOffsets(partitions, READ_TIMEOUT);
            var copies = new ArrayList<DeadLetter>();
            var deadline = System.nanoTime() + READ_TIMEOUT.toNanos();
            while (!reachedEnd(consumer, endOffsets)) {
                if (System.nanoTime() > deadline) {
                    throw new IllegalStateException("Timed out reading " + topic + " up to " + endOffsets);
                }
                for (var record : consumer.poll(POLL)) {
                    if (isBefore(record, endOffsets)
                            && key.equals(record.key())
                            && groupId.equals(header(record.headers(), ORIGINAL_CONSUMER_GROUP))) {
                        copies.add(new DeadLetter(
                                record.key(), record.value(), header(record.headers(), EventHeaders.EVENT_ID)));
                    }
                }
            }
            return copies;
        }
    }

    private static boolean reachedEnd(KafkaConsumer<String, byte[]> consumer, Map<TopicPartition, Long> endOffsets) {
        return endOffsets.entrySet().stream()
                .allMatch(entry -> consumer.position(entry.getKey(), READ_TIMEOUT) >= entry.getValue());
    }

    private static boolean isBefore(ConsumerRecord<String, byte[]> record, Map<TopicPartition, Long> endOffsets) {
        return record.offset() < endOffsets.get(new TopicPartition(record.topic(), record.partition()));
    }

    private static String header(Headers headers, String name) {
        var header = headers.lastHeader(name);
        return header == null || header.value() == null ? null : new String(header.value(), UTF_8);
    }

    /**
     * One dead-letter copy, as the tests compare it.
     *
     * @param key the record key
     * @param value the value bytes, or null for a record that had none
     * @param eventId the {@code X-Event-Id} header's text, or null when the record had none
     */
    public record DeadLetter(String key, byte[] value, String eventId) {}
}
