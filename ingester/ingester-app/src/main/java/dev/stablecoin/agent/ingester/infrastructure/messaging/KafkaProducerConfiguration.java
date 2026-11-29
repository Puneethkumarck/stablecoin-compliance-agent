package dev.stablecoin.agent.ingester.infrastructure.messaging;

import dev.stablecoin.agent.ingester.api.event.IngesterEvent;
import tools.jackson.databind.json.JsonMapper;
import org.apache.kafka.common.serialization.StringSerializer;
import org.springframework.boot.kafka.autoconfigure.KafkaProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.core.DefaultKafkaProducerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.core.ProducerFactory;
import org.springframework.kafka.support.serializer.JacksonJsonSerializer;

/**
 * The producer the outbox handler sends with (design D5). Values are written by Boot's auto-configured
 * {@link JsonMapper}, the one namastack stores payloads with, so a {@code spring.jackson.*} setting changes the stored
 * payload and the wire format together. The value serializer is built here, not named in
 * {@code spring.kafka.producer.value-serializer}, because Spring Kafka would then create its own mapper.
 *
 * <p>Type headers stay on: {@code __TypeId__} carries the event's class name, which Answering resolves against
 * {@code ingester-api}. Every other producer setting still comes from {@code spring.kafka.*}. Defining these beans
 * makes Boot's own producer factory and template back off.
 *
 * <p>Startup fails if the producer could deliver a record after the handler stopped waiting for it (#6 design D2).
 */
@Configuration
class KafkaProducerConfiguration {

    @Bean
    ProducerFactory<String, IngesterEvent> kafkaProducerFactory(
            KafkaProperties properties, JsonMapper jsonMapper, OutboxDeliveryProperties delivery) {
        var producerProperties = properties.buildProducerProperties();
        ProducerTimeoutCheck.check(producerProperties, delivery.sendTimeout());
        return new DefaultKafkaProducerFactory<>(
                producerProperties, new StringSerializer(), new JacksonJsonSerializer<>(jsonMapper));
    }

    @Bean
    KafkaTemplate<String, IngesterEvent> kafkaTemplate(ProducerFactory<String, IngesterEvent> producerFactory) {
        return new KafkaTemplate<>(producerFactory);
    }
}
