package dev.stablecoin.agent.answering.application.config;

import dev.stablecoin.agent.ingester.api.event.SourceFetchFailed;
import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.common.serialization.ByteArraySerializer;
import org.apache.kafka.common.serialization.StringSerializer;
import org.springframework.boot.kafka.autoconfigure.DefaultKafkaProducerFactoryCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.kafka.core.DefaultKafkaProducerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.core.ProducerFactory;

/**
 * The dead-letter sender and the dead-letter topics Answering writes (#8 design D4, D5). Boot's own producer factory
 * is kept, so {@code spring.kafka.*} still applies; only its serializers are set here. Defining a
 * {@link KafkaTemplate} makes Boot's general-purpose one back off, so this is the context's only sender.
 */
@Configuration
class DeadLetterProducerConfiguration {

    // Placeholders like the ingester's: dead letters are rare, and order on a dead-letter topic doesn't matter.
    private static final int DEAD_LETTER_PARTITIONS = 1;
    private static final int DEAD_LETTER_REPLICAS = 1;

    @Bean
    DefaultKafkaProducerFactoryCustomizer deadLetterSerializers() {
        return DeadLetterProducerConfiguration::customize;
    }

    @Bean
    @SuppressWarnings("unchecked")
    KafkaTemplate<String, byte[]> deadLetterKafkaTemplate(ProducerFactory<?, ?> producerFactory) {
        return new DeadLetterKafkaTemplate((ProducerFactory<String, byte[]>) producerFactory);
    }

    @Bean
    NewTopic sourceFetchFailedDeadLetterTopic() {
        return TopicBuilder.name(SourceFetchFailed.TOPIC + DeadLetterKafkaTemplate.DEAD_LETTER_SUFFIX)
                .partitions(DEAD_LETTER_PARTITIONS)
                .replicas(DEAD_LETTER_REPLICAS)
                .build();
    }

    @SuppressWarnings("unchecked")
    private static void customize(DefaultKafkaProducerFactory<?, ?> factory) {
        var typed = (DefaultKafkaProducerFactory<String, byte[]>) factory;
        typed.setKeySerializerSupplier(StringSerializer::new);
        typed.setValueSerializerSupplier(ByteArraySerializer::new);
    }
}
