package dev.stablecoin.agent.ingester.infrastructure.messaging;

import static org.assertj.core.api.Assertions.assertThat;

import dev.stablecoin.agent.ingester.FullContextIntegrationTest;
import dev.stablecoin.agent.ingester.api.event.SourceFetchFailed;
import java.util.List;
import java.util.Map;
import org.apache.kafka.clients.admin.AdminClient;
import org.apache.kafka.clients.admin.AdminClientConfig;
import org.junit.jupiter.api.Test;

/** The ingester creates the topics it writes; the test broker creates none on its own (design D8). */
class KafkaTopicIT extends FullContextIntegrationTest {

    @Test
    void shouldCreateSourceFetchFailedTopicWithThreePartitions() throws Exception {
        // given
        var expected = new Topic(SourceFetchFailed.TOPIC, 3);

        // when
        Topic actual;
        try (var admin =
                AdminClient.create(Map.of(AdminClientConfig.BOOTSTRAP_SERVERS_CONFIG, KAFKA.getBootstrapServers()))) {
            var description = admin.describeTopics(List.of(SourceFetchFailed.TOPIC))
                    .allTopicNames()
                    .get()
                    .get(SourceFetchFailed.TOPIC);
            actual = new Topic(description.name(), description.partitions().size());
        }

        // then
        assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    }

    private record Topic(String name, int partitions) {}
}
