package dev.stablecoin.agent.ingester;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.common.TopicPartition;
import org.apache.kafka.common.serialization.ByteArrayDeserializer;
import org.apache.kafka.common.serialization.StringDeserializer;

/**
 * Reads one topic from the end offsets it had when the reader was opened, keeping the value bytes exactly as sent
 * (design D10, D12). Open it before publishing, so that records earlier tests sent are never mistaken for this one.
 * It assigns every partition itself and joins no consumer group.
 */
public final class KafkaTopicReader implements AutoCloseable {

    /** How long "nothing more arrives" is watched for: about 25 outbox polling cycles at 200 ms (design D12). */
    public static final Duration BOUNDED_WAIT = Duration.ofSeconds(5);

    /** How long a record that should arrive is waited for, with room for a new context to claim its partitions. */
    public static final Duration ARRIVAL_TIMEOUT = Duration.ofSeconds(30);

    private static final Duration POLL_INTERVAL = Duration.ofMillis(100);

    private final KafkaConsumer<String, byte[]> consumer;
    private final List<ConsumerRecord<String, byte[]>> received = new ArrayList<>();

    private KafkaTopicReader(KafkaConsumer<String, byte[]> consumer) {
        this.consumer = consumer;
    }

    public static KafkaTopicReader fromEnd(String bootstrapServers, String topic) {
        var consumer = new KafkaConsumer<>(
                Map.<String, Object>of(
                        ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG,
                        bootstrapServers,
                        ConsumerConfig.ENABLE_AUTO_COMMIT_CONFIG,
                        false),
                new StringDeserializer(),
                new ByteArrayDeserializer());
        var partitions = consumer.partitionsFor(topic).stream()
                .map(info -> new TopicPartition(topic, info.partition()))
                .toList();
        consumer.assign(partitions);
        consumer.seekToEnd(partitions);
        // seekToEnd is lazy; reading each position fixes the offsets now, before anything is published.
        partitions.forEach(consumer::position);
        return new KafkaTopicReader(consumer);
    }

    /** Waits until {@code count} records with this key have arrived, and returns every one received so far. */
    public List<ConsumerRecord<String, byte[]>> awaitRecords(String key, int count) {
        var deadline = Instant.now().plus(ARRIVAL_TIMEOUT);
        while (withKey(key).size() < count && Instant.now().isBefore(deadline)) {
            poll();
        }
        var records = withKey(key);
        if (records.size() < count) {
            throw new AssertionError("Expected %d record(s) with key %s within %s, but %d arrived"
                    .formatted(count, key, ARRIVAL_TIMEOUT, records.size()));
        }
        return records;
    }

    /** Keeps reading for {@link #BOUNDED_WAIT}, then returns every record with this key received so far. */
    public List<ConsumerRecord<String, byte[]>> recordsWithinBoundedWait(String key) {
        var deadline = Instant.now().plus(BOUNDED_WAIT);
        while (Instant.now().isBefore(deadline)) {
            poll();
        }
        return withKey(key);
    }

    @Override
    public void close() {
        consumer.close();
    }

    private void poll() {
        consumer.poll(POLL_INTERVAL).forEach(received::add);
    }

    private List<ConsumerRecord<String, byte[]>> withKey(String key) {
        return received.stream().filter(record -> key.equals(record.key())).toList();
    }
}
