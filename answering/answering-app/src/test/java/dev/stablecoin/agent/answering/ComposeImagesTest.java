package dev.stablecoin.agent.answering;

import static org.assertj.core.api.Assertions.assertThat;

import lombok.SneakyThrows;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.yaml.snakeyaml.Yaml;

/** The test setup runs the same PostgreSQL and Kafka images as the local system (design D13). */
class ComposeImagesTest {

    @Test
    void shouldUseComposeImagesInTestContainers() {
        // given
        var expected = new Images(TestContainerSupport.POSTGRES_IMAGE, TestContainerSupport.KAFKA_IMAGE);

        // when
        var services = composeServices();
        var actual = new Images(image(services, "postgres"), image(services, "kafka"));

        // then
        assertThat(actual)
                .as("images in compose.yaml (actual) and in TestContainerSupport (expected)")
                .usingRecursiveComparison()
                .isEqualTo(expected);
    }

    // Gradle passes the root compose.yaml and declares it as an input of this task.
    @SneakyThrows
    @SuppressWarnings("unchecked")
    private static Map<String, Map<String, Object>> composeServices() {
        var composeFile = Path.of(System.getProperty("sca.compose-file"));
        try (var reader = Files.newBufferedReader(composeFile)) {
            Map<String, Object> compose = new Yaml().load(reader);
            return (Map<String, Map<String, Object>>) compose.get("services");
        }
    }

    private static String image(Map<String, Map<String, Object>> services, String service) {
        return (String) services.get(service).get("image");
    }

    private record Images(String postgres, String kafka) {}
}
