package dev.stablecoin.agent.answering;

import static lombok.AccessLevel.PRIVATE;
import static org.awaitility.Awaitility.await;

import lombok.NoArgsConstructor;
import lombok.SneakyThrows;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.apache.kafka.clients.admin.Admin;
import org.apache.kafka.clients.admin.AdminClientConfig;
import org.apache.kafka.clients.admin.ListConsumerGroupOffsetsSpec;
import org.apache.kafka.clients.admin.OffsetSpec;
import org.apache.kafka.clients.consumer.OffsetAndMetadata;
import org.apache.kafka.common.TopicPartition;

/**
 * Waits until a consumer group has handled every record on a topic (#8 design D7). A same-key sentinel proves only
 * its own partition is handled; a fresh group starts from the earliest offset on every partition, so a counter read
 * before the others are drained still moves.
 */
@NoArgsConstructor(access = PRIVATE)
public final class ConsumerGroupDrain {

    private static final Duration POLL = Duration.ofMillis(200);

    /**
     * Waits until the group's committed offset equals the end offset on every partition of the topic. A partition the
     * group never committed on counts as drained only when it is empty.
     */
    public static void awaitDrained(String bootstrapServers, String topic, String groupId, Duration timeout) {
        try (var admin = Admin.create(Map.of(AdminClientConfig.BOOTSTRAP_SERVERS_CONFIG, bootstrapServers))) {
            await().atMost(timeout).pollInterval(POLL).until(() -> isDrained(admin, topic, groupId));
        }
    }

    @SneakyThrows
    private static boolean isDrained(Admin admin, String topic, String groupId) {
        var partitions = admin.describeTopics(List.of(topic)).allTopicNames().get().get(topic).partitions().stream()
                .map(info -> new TopicPartition(topic, info.partition()))
                .toList();
        var earliest = offsets(admin, partitions, OffsetSpec.earliest());
        var latest = offsets(admin, partitions, OffsetSpec.latest());
        var committed = admin.listConsumerGroupOffsets(
                        Map.of(groupId, new ListConsumerGroupOffsetsSpec().topicPartitions(partitions)))
                .partitionsToOffsetAndMetadata(groupId)
                .get();
        return partitions.stream().allMatch(partition -> {
            OffsetAndMetadata offset = committed.get(partition);
            return offset == null
                    ? earliest.get(partition).equals(latest.get(partition))
                    : offset.offset() == latest.get(partition);
        });
    }

    @SneakyThrows
    private static Map<TopicPartition, Long> offsets(Admin admin, List<TopicPartition> partitions, OffsetSpec spec) {
        return admin
                .listOffsets(partitions.stream().collect(Collectors.toMap(Function.identity(), partition -> spec)))
                .all()
                .get()
                .entrySet()
                .stream()
                .collect(Collectors.toMap(
                        Map.Entry::getKey, entry -> entry.getValue().offset()));
    }
}
