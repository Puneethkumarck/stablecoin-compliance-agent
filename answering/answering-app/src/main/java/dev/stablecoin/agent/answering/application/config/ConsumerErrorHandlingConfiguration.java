package dev.stablecoin.agent.answering.application.config;

import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.core.KafkaAdmin;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.DefaultErrorHandler;

/**
 * The error handler Boot's listener container factory picks up, so every listener inherits it with no code of its
 * own (#8 design D2–D4). {@link ConsumerErrorHandling} builds it.
 */
@Configuration
@EnableConfigurationProperties(InboxRetryProperties.class)
class ConsumerErrorHandlingConfiguration {

    @Bean
    DefaultErrorHandler consumerErrorHandler(
            KafkaTemplate<String, byte[]> deadLetterKafkaTemplate,
            KafkaAdmin kafkaAdmin,
            MeterRegistry meterRegistry,
            InboxRetryProperties retry) {
        return ConsumerErrorHandling.errorHandler(deadLetterKafkaTemplate, kafkaAdmin, meterRegistry, retry);
    }
}
