package dev.stablecoin.agent.answering.application.config;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.springframework.kafka.support.mapping.AbstractJavaTypeMapper.DEFAULT_CLASSID_FIELD_NAME;

import dev.stablecoin.agent.ingester.api.event.IngesterEvent;
import tools.jackson.databind.json.JsonMapper;
import java.util.Arrays;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.apache.kafka.common.errors.SerializationException;
import org.apache.kafka.common.serialization.Deserializer;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.springframework.boot.kafka.autoconfigure.DefaultKafkaConsumerFactoryCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.core.DefaultKafkaConsumerFactory;
import org.springframework.kafka.support.serializer.ErrorHandlingDeserializer;
import org.springframework.kafka.support.serializer.JacksonJsonDeserializer;
import org.springframework.kafka.support.serializer.JacksonJsonTypeResolver;

/**
 * The deserializers of Answering's consumer, set on Boot's own consumer factory so that it still takes its settings
 * from {@code spring.kafka.*} (design D2).
 *
 * <p>Values are read with Boot's {@link JsonMapper}, the configuration the ingester sends with. A value is accepted
 * only when its {@code __TypeId__} header names one of the ingester's event records: Spring Kafka's trusted packages
 * always include {@code java.lang} and {@code java.util}, so they can't hold values to the contract on their own.
 * Anything else fails inside the deserializer, which {@link ErrorHandlingDeserializer} reports as a deserialization
 * failure instead of letting it reach the listener. So does a missing or non-UUID {@code X-Event-Id}, checked before
 * the value is read (#8 design D1).
 */
@Configuration
class KafkaConsumerConfiguration {

    private static final Map<String, Class<?>> CONTRACT_TYPES = Arrays.stream(
                    IngesterEvent.class.getPermittedSubclasses())
            .collect(Collectors.toUnmodifiableMap(Class::getName, Function.identity()));

    @Bean
    DefaultKafkaConsumerFactoryCustomizer ingesterEventDeserializers(JsonMapper jsonMapper) {
        return factory -> customize(factory, jsonMapper);
    }

    @SuppressWarnings("unchecked")
    private static void customize(DefaultKafkaConsumerFactory<?, ?> factory, JsonMapper jsonMapper) {
        var typed = (DefaultKafkaConsumerFactory<String, IngesterEvent>) factory;
        typed.setKeyDeserializerSupplier(() -> new ErrorHandlingDeserializer<>(new StringDeserializer()));
        typed.setValueDeserializerSupplier(
                () -> new ErrorHandlingDeserializer<>(new EventIdCheckingDeserializer(valueDeserializer(jsonMapper))));
    }

    private static Deserializer<IngesterEvent> valueDeserializer(JsonMapper jsonMapper) {
        var deserializer = new JacksonJsonDeserializer<IngesterEvent>(IngesterEvent.class, jsonMapper);
        deserializer.addTrustedPackages(IngesterEvent.class.getPackageName());
        deserializer.setTypeResolver(contractTypes(jsonMapper));
        return deserializer;
    }

    private static JacksonJsonTypeResolver contractTypes(JsonMapper jsonMapper) {
        return (topic, data, headers) -> {
            var header = headers.lastHeader(DEFAULT_CLASSID_FIELD_NAME);
            var name = header == null ? null : new String(header.value(), UTF_8);
            var type = name == null ? null : CONTRACT_TYPES.get(name);
            if (type == null) {
                throw new SerializationException(
                        "Record on " + topic + " has type header " + name + ", which is not an ingester event");
            }
            return jsonMapper.constructType(type);
        };
    }
}
