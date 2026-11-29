package dev.stablecoin.agent.ingester.infrastructure.messaging;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.util.Map;
import org.junit.jupiter.api.Test;

class ProducerTimeoutCheckTest {

    private static final Duration SEND_WAIT = Duration.ofSeconds(10);
    private static final String SOME_BOOTSTRAP_SERVERS = "localhost:9094";

    @Test
    void shouldAcceptDeliveryTimeoutBelowSendWait() {
        // given
        var producerProperties = Map.<String, Object>of(
                "bootstrap.servers",
                SOME_BOOTSTRAP_SERVERS,
                "max.block.ms",
                "3000",
                "request.timeout.ms",
                "4000",
                "delivery.timeout.ms",
                "5000");

        // when/then
        assertThatCode(() -> ProducerTimeoutCheck.check(producerProperties, SEND_WAIT))
                .doesNotThrowAnyException();
    }

    @Test
    void shouldRejectDeliveryTimeoutEqualToSendWait() {
        // given
        var producerProperties = Map.<String, Object>of(
                "bootstrap.servers",
                SOME_BOOTSTRAP_SERVERS,
                "request.timeout.ms",
                "4000",
                "delivery.timeout.ms",
                "10000");

        // when/then
        assertThatThrownBy(() -> ProducerTimeoutCheck.check(producerProperties, SEND_WAIT))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("The producer's delivery.timeout.ms (10000 ms) must be below sca.outbox.send-timeout"
                        + " (10000 ms), or a send the handler reports as failed can still arrive beside its retry");
    }

    @Test
    void shouldRejectKafkaDefaultDeliveryTimeoutWhenUnset() {
        // given
        var producerProperties = Map.<String, Object>of("bootstrap.servers", SOME_BOOTSTRAP_SERVERS);

        // when/then
        assertThatThrownBy(() -> ProducerTimeoutCheck.check(producerProperties, SEND_WAIT))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageStartingWith("The producer's delivery.timeout.ms (120000 ms) must be below");
    }
}
