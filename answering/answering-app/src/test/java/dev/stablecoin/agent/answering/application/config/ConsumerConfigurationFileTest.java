package dev.stablecoin.agent.answering.application.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.source.ConfigurationPropertySources;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.core.io.ClassPathResource;

/**
 * Reads {@code application.yml} itself, without starting the application, so the consumer's retry backoff and the
 * dead-letter producer's timeouts are checked as written (#8 design D3, D5). Each key is read as a raw string, so a
 * missing or misspelt key fails here instead of falling back to a default.
 */
class ConsumerConfigurationFileTest {

    @Test
    void shouldRetryAndDeadLetterAtProductionPace() throws IOException {
        // given
        var expected = new ConsumerSettings("1s", "2", "60s", "3000", "4000", "5000");

        // when
        var actual = settingsFrom("application.yml");

        // then
        assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    }

    private static ConsumerSettings settingsFrom(String file) throws IOException {
        var binder = new Binder(ConfigurationPropertySources.from(
                new YamlPropertySourceLoader().load(file, new ClassPathResource(file))));
        var retry = "sca.inbox.retry.";
        var producer = "spring.kafka.producer.properties.";
        return new ConsumerSettings(
                raw(binder, retry + "initial-interval"),
                raw(binder, retry + "multiplier"),
                raw(binder, retry + "max-interval"),
                raw(binder, producer + "max.block.ms"),
                raw(binder, producer + "request.timeout.ms"),
                raw(binder, producer + "delivery.timeout.ms"));
    }

    /** The value as written in the file, or null when the key is absent. */
    private static String raw(Binder binder, String name) {
        return binder.bind(name, String.class).orElse(null);
    }

    private record ConsumerSettings(
            String initialInterval,
            String multiplier,
            String maxInterval,
            String maxBlockMs,
            String requestTimeoutMs,
            String deliveryTimeoutMs) {}
}
