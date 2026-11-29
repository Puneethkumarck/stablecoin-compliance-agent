package dev.stablecoin.agent.ingester.infrastructure.messaging;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.util.ArrayList;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.source.ConfigurationPropertySources;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.core.env.PropertySource;
import org.springframework.core.io.ClassPathResource;

/**
 * Reads the configuration files themselves, without starting the application, so the production retry, ordering and
 * delivery values are checked as written (design D8). Each key is read as written, not bound to its settings class:
 * namastack's own defaults equal several production values, and would hide a missing or misspelt key.
 */
class OutboxConfigurationTest {

    private static final String NO_LIMIT = "2147483647";

    @Test
    void shouldNeverGiveUpOnARecordInProductionConfiguration() throws IOException {
        // given
        var expected = new OutboxSettings(
                NO_LIMIT, "exponential", "1s", "2.0", "60s", "true", "3000", "4000", "5000", "10s", "5m");

        // when
        var actual = settingsFrom("application.yml");

        // then
        assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    }

    @Test
    void shouldKeepRetryLimitAndOrderingInTestProfile() throws IOException {
        // given
        var expected = new TestProfileSettings(NO_LIMIT, "true", "10ms", "100ms");

        // when
        var settings = settingsFrom("application-test.yml", "application.yml");
        var actual = new TestProfileSettings(
                settings.maxRetries(), settings.stopOnFirstFailure(), settings.initialDelay(), settings.maxDelay());

        // then
        assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    }

    /** Reads the files in order of precedence, the first one winning, as profile files win over application.yml. */
    private static OutboxSettings settingsFrom(String... files) throws IOException {
        var sources = new ArrayList<PropertySource<?>>();
        for (var file : files) {
            sources.addAll(new YamlPropertySourceLoader().load(file, new ClassPathResource(file)));
        }
        var binder = new Binder(ConfigurationPropertySources.from(sources));
        var retry = "namastack.outbox.retry.";
        var producer = "spring.kafka.producer.properties.";
        return new OutboxSettings(
                raw(binder, retry + "max-retries"),
                raw(binder, retry + "policy"),
                raw(binder, retry + "exponential.initial-delay"),
                raw(binder, retry + "exponential.multiplier"),
                raw(binder, retry + "exponential.max-delay"),
                raw(binder, "namastack.outbox.processing.stop-on-first-failure"),
                raw(binder, producer + "max.block.ms"),
                raw(binder, producer + "request.timeout.ms"),
                raw(binder, producer + "delivery.timeout.ms"),
                raw(binder, "sca.outbox.send-timeout"),
                raw(binder, "sca.outbox.stuck-after"));
    }

    /** The value as written in the file, or null when the key is absent. */
    private static String raw(Binder binder, String name) {
        return binder.bind(name, String.class).orElse(null);
    }

    private record OutboxSettings(
            String maxRetries,
            String policy,
            String initialDelay,
            String multiplier,
            String maxDelay,
            String stopOnFirstFailure,
            String maxBlockMs,
            String requestTimeoutMs,
            String deliveryTimeoutMs,
            String sendTimeout,
            String stuckAfter) {}

    private record TestProfileSettings(
            String maxRetries, String stopOnFirstFailure, String initialDelay, String maxDelay) {}
}
