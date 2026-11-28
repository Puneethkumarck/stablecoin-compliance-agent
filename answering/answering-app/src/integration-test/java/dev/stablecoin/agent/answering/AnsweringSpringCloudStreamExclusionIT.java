package dev.stablecoin.agent.answering;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.bind.Bindable;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.core.env.Environment;

/** Spring Cloud Stream must not start even if it reaches the classpath transitively (system design §3.1, design D10). */
class AnsweringSpringCloudStreamExclusionIT extends FullContextIntegrationTest {

    private static final List<String> SPRING_CLOUD_STREAM_AUTO_CONFIGURATIONS = List.of(
            "org.springframework.cloud.stream.config.BindingServiceConfiguration",
            "org.springframework.cloud.stream.function.FunctionConfiguration",
            "org.springframework.cloud.stream.config.BindersHealthIndicatorAutoConfiguration",
            "org.springframework.cloud.stream.config.BindingsEndpointAutoConfiguration",
            "org.springframework.cloud.stream.config.ChannelsEndpointAutoConfiguration");

    @Autowired
    private Environment environment;

    @Test
    void shouldExcludeSpringCloudStreamAutoConfigurations() {
        // when
        var excluded = Binder.get(environment)
                .bind("spring.autoconfigure.exclude", Bindable.listOf(String.class))
                .orElse(List.of());

        // then
        assertThat(excluded).containsAll(SPRING_CLOUD_STREAM_AUTO_CONFIGURATIONS);
    }
}
