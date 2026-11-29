package dev.stablecoin.agent.ingester.infrastructure.messaging;

import static org.assertj.core.api.Assertions.assertThat;

import io.namastack.outbox.OutboxProperties;
import java.io.IOException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.bind.Bindable;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.source.ConfigurationPropertySources;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.core.env.PropertySource;
import org.springframework.core.io.ClassPathResource;

/**
 * Reads the configuration files themselves, without starting the application, so the production retry, ordering and
 * delivery values are checked as written (design D8).
 */
class OutboxConfigurationTest {

    private static final int NO_LIMIT = Integer.MAX_VALUE;

    @Test
    void shouldNeverGiveUpOnARecordInProductionConfiguration() throws IOException {
        // given
        var expected = new OutboxSettings(
                NO_LIMIT,
                "exponential",
                Duration.ofSeconds(1),
                2.0,
                Duration.ofSeconds(60),
                true,
                Map.of("max.block.ms", "3000", "request.timeout.ms", "4000", "delivery.timeout.ms", "5000"),
                new OutboxDeliveryProperties(Duration.ofSeconds(10), Duration.ofMinutes(5)));

        // when
        var actual = settingsFrom("application.yml");

        // then
        assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    }

    @Test
    void shouldKeepRetryLimitAndOrderingInTestProfile() throws IOException {
        // given
        var expected = new TestProfileSettings(NO_LIMIT, true, Duration.ofMillis(10), Duration.ofMillis(100));

        // when
        var settings = settingsFrom("application-test.yml", "application.yml");
        var actual = new TestProfileSettings(
                settings.maxRetries(), settings.stopOnFirstFailure(), settings.initialDelay(), settings.maxDelay());

        // then
        assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    }

    /** Binds the files in order of precedence, the first one winning, as profile files win over application.yml. */
    private static OutboxSettings settingsFrom(String... files) throws IOException {
        var sources = new ArrayList<PropertySource<?>>();
        for (var file : files) {
            sources.addAll(new YamlPropertySourceLoader().load(file, new ClassPathResource(file)));
        }
        var binder = new Binder(ConfigurationPropertySources.from(sources));
        var outbox = binder.bindOrCreate("namastack.outbox", OutboxProperties.class);
        var producer = binder.bind("spring.kafka.producer.properties", Bindable.mapOf(String.class, String.class))
                .orElse(Map.of());
        var delivery = binder.bind("sca.outbox", OutboxDeliveryProperties.class).orElse(null);
        var retry = outbox.getRetry();
        return new OutboxSettings(
                retry.getMaxRetries(),
                retry.getPolicy(),
                retry.getExponential().getInitialDelay(),
                retry.getExponential().getMultiplier(),
                retry.getExponential().getMaxDelay(),
                outbox.getProcessing().getStopOnFirstFailure(),
                producer,
                delivery);
    }

    private record OutboxSettings(
            int maxRetries,
            String policy,
            Duration initialDelay,
            double multiplier,
            Duration maxDelay,
            boolean stopOnFirstFailure,
            Map<String, String> producerProperties,
            OutboxDeliveryProperties delivery) {}

    private record TestProfileSettings(
            int maxRetries, boolean stopOnFirstFailure, Duration initialDelay, Duration maxDelay) {}
}
