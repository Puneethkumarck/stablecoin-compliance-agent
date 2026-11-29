package dev.stablecoin.agent.ingester.infrastructure.messaging;

import static lombok.AccessLevel.PRIVATE;

import lombok.NoArgsConstructor;
import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import org.apache.kafka.clients.producer.ProducerConfig;
import org.apache.kafka.common.serialization.StringSerializer;

/**
 * Refuses a producer that could still deliver a record after the handler gave up waiting for it (#6 design D2).
 * {@code max.block.ms} is spent inside {@code send} itself, before the handler's wait starts, so only
 * {@code delivery.timeout.ms} has to be shorter than the wait.
 */
@NoArgsConstructor(access = PRIVATE)
final class ProducerTimeoutCheck {

    /**
     * @param producerProperties the producer's properties; unset ones take Kafka's defaults
     * @throws IllegalStateException if {@code delivery.timeout.ms} is not below {@code sendWait}
     */
    static void check(Map<String, Object> producerProperties, Duration sendWait) {
        var deliveryTimeoutMs = (int) parsed(producerProperties).get(ProducerConfig.DELIVERY_TIMEOUT_MS_CONFIG);
        if (deliveryTimeoutMs >= sendWait.toMillis()) {
            throw new IllegalStateException(("The producer's delivery.timeout.ms (%d ms) must be below"
                            + " sca.outbox.send-timeout (%d ms), or a send the handler reports as failed can still"
                            + " arrive beside its retry")
                    .formatted(deliveryTimeoutMs, sendWait.toMillis()));
        }
    }

    // Parsed by Kafka's own definition, so defaults and string values count, without the config dump a ProducerConfig
    // logs. The serializers are passed to the producer factory as instances, so they are absent here; the definition
    // requires them, and they don't affect the timeouts.
    private static Map<String, Object> parsed(Map<String, Object> producerProperties) {
        var properties = new HashMap<>(producerProperties);
        properties.putIfAbsent(ProducerConfig.KEY_SERIALIZER_CLASS_CONFIG, StringSerializer.class);
        properties.putIfAbsent(ProducerConfig.VALUE_SERIALIZER_CLASS_CONFIG, StringSerializer.class);
        return ProducerConfig.configDef().parse(properties);
    }
}
