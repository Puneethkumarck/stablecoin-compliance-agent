package dev.stablecoin.agent.ingester.infrastructure.messaging;

import dev.stablecoin.agent.ingester.api.event.SourceFetchFailed;
import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;

/**
 * The topics the ingester writes, created by Boot's {@code KafkaAdmin} at startup, so nothing depends on broker
 * auto-creation (design D8).
 */
@Configuration
class KafkaTopicConfiguration {

    // Placeholders until real volumes are known: three partitions, and one replica for the single local broker.
    private static final int SOURCE_FETCH_FAILED_PARTITIONS = 3;
    private static final int SOURCE_FETCH_FAILED_REPLICAS = 1;

    @Bean
    NewTopic sourceFetchFailedTopic() {
        return TopicBuilder.name(SourceFetchFailed.TOPIC)
                .partitions(SOURCE_FETCH_FAILED_PARTITIONS)
                .replicas(SOURCE_FETCH_FAILED_REPLICAS)
                .build();
    }
}
