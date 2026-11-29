package dev.stablecoin.agent.ingester.infrastructure.messaging;

import static org.assertj.core.api.Assertions.assertThat;

import dev.stablecoin.agent.ingester.FullContextIntegrationTest;
import dev.stablecoin.agent.ingester.api.event.IngesterEvent;
import tools.jackson.databind.json.JsonMapper;
import org.apache.kafka.common.serialization.Serializer;
import org.apache.kafka.common.serialization.StringSerializer;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.serializer.JacksonJsonSerializer;
import org.springframework.test.util.ReflectionTestUtils;

/** The record value is written with Boot's JsonMapper, the same one the outbox stores payloads with (design D5). */
class KafkaProducerConfigurationIT extends FullContextIntegrationTest {

    @Autowired
    private KafkaTemplate<String, IngesterEvent> kafkaTemplate;

    @Autowired
    private JsonMapper jsonMapper;

    @Test
    void shouldSerializeValuesWithContextJsonMapperAndTypeHeaders() {
        // given
        var expected = new Serializers(StringSerializer.class, JacksonJsonSerializer.class, true, true);

        // when
        var producerFactory = kafkaTemplate.getProducerFactory();
        var valueSerializer = producerFactory.getValueSerializer();
        var actual = new Serializers(
                classOf(producerFactory.getKeySerializer()),
                classOf(valueSerializer),
                // The serializer exposes no getter for its mapper, so the field is read directly.
                valueSerializer != null && ReflectionTestUtils.getField(valueSerializer, "jsonMapper") == jsonMapper,
                valueSerializer instanceof JacksonJsonSerializer<?> json && json.isAddTypeInfo());

        // then
        assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    }

    private static Class<?> classOf(Serializer<?> serializer) {
        return serializer == null ? null : serializer.getClass();
    }

    private record Serializers(
            Class<?> keySerializer, Class<?> valueSerializer, boolean usesContextJsonMapper, boolean addsTypeInfo) {}
}
