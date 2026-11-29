package dev.stablecoin.agent.ingester;

import static dev.stablecoin.agent.ingester.FullContextIntegrationTest.KAFKA;
import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import org.apache.kafka.clients.admin.Admin;
import org.apache.kafka.clients.admin.AdminClientConfig;
import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.clients.producer.KafkaProducer;
import org.apache.kafka.clients.producer.ProducerConfig;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.common.serialization.StringSerializer;
import org.junit.jupiter.api.Test;

class OutageKafkaIT {

    private static final Duration RECONNECT_TIMEOUT = Duration.ofSeconds(20);

    private final OutageKafka outageKafka = OutageKafka.get();

    @Test
    void shouldCutOffAndRestoreBrokerAtTheSameAddressWithoutTouchingSharedBroker() throws Exception {
        // given
        var topic = "outage-check-" + UUID.randomUUID();
        createTopic(outageKafka.directBootstrapServers(), topic);
        var expected = new Reachability(true, false, true, true);

        try (var producer = producer(outageKafka.proxiedBootstrapServers())) {
            // when
            var beforeCut = sends(producer, topic);
            outageKafka.cutOff();
            boolean duringCut;
            boolean sharedDuringCut;
            try {
                duringCut = sends(producer, topic);
                sharedDuringCut = reachable(KAFKA.getBootstrapServers());
            } finally {
                outageKafka.restore();
            }
            var afterRestore = sendsWithin(producer, topic, RECONNECT_TIMEOUT);

            // then
            assertThat(new Reachability(beforeCut, duringCut, sharedDuringCut, afterRestore))
                    .usingRecursiveComparison()
                    .isEqualTo(expected);
        }
    }

    private static boolean sends(KafkaProducer<String, String> producer, String topic) {
        try {
            producer.send(new ProducerRecord<>(topic, "key", "value")).get(3, TimeUnit.SECONDS);
            return true;
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            return false;
        } catch (Exception ex) {
            return false;
        }
    }

    private static boolean sendsWithin(KafkaProducer<String, String> producer, String topic, Duration timeout) {
        var deadline = Instant.now().plus(timeout);
        while (Instant.now().isBefore(deadline)) {
            if (sends(producer, topic)) {
                return true;
            }
        }
        return false;
    }

    private static boolean reachable(String bootstrapServers) {
        try (var admin = admin(bootstrapServers)) {
            admin.listTopics().names().get(5, TimeUnit.SECONDS);
            return true;
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            return false;
        } catch (Exception ex) {
            return false;
        }
    }

    private static void createTopic(String bootstrapServers, String topic) throws Exception {
        try (var admin = admin(bootstrapServers)) {
            admin.createTopics(List.of(new NewTopic(topic, 1, (short) 1))).all().get(10, TimeUnit.SECONDS);
        }
    }

    private static Admin admin(String bootstrapServers) {
        return Admin.create(Map.of(AdminClientConfig.BOOTSTRAP_SERVERS_CONFIG, bootstrapServers));
    }

    // Short timeouts, so a send during the cut fails in about a second (#6 design D7).
    private static KafkaProducer<String, String> producer(String bootstrapServers) {
        return new KafkaProducer<>(
                Map.of(
                        ProducerConfig.BOOTSTRAP_SERVERS_CONFIG, bootstrapServers,
                        ProducerConfig.MAX_BLOCK_MS_CONFIG, 1000,
                        ProducerConfig.REQUEST_TIMEOUT_MS_CONFIG, 1000,
                        ProducerConfig.DELIVERY_TIMEOUT_MS_CONFIG, 1500),
                new StringSerializer(),
                new StringSerializer());
    }

    private record Reachability(boolean beforeCut, boolean duringCut, boolean sharedDuringCut, boolean afterRestore) {}
}
