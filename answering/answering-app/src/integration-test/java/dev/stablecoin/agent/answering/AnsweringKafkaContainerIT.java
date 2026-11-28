package dev.stablecoin.agent.answering;

import static org.assertj.core.api.Assertions.assertThat;

import lombok.SneakyThrows;
import java.util.List;
import org.junit.jupiter.api.Test;

/** The test broker creates no topic on its own, as the local one doesn't (design D13). */
class AnsweringKafkaContainerIT extends FullContextIntegrationTest {

    // Inside the container, the broker's internal listener and node id as Testcontainers configures them.
    private static final String INTERNAL_BOOTSTRAP_SERVER = "localhost:9093";
    private static final String NODE_ID = "1";

    @Test
    @SneakyThrows
    void shouldDisableTopicAutoCreation() {
        // given
        var expected = List.of("auto.create.topics.enable=false");

        // when
        var result = KAFKA.execInContainer(
                "/opt/kafka/bin/kafka-configs.sh",
                "--bootstrap-server",
                INTERNAL_BOOTSTRAP_SERVER,
                "--entity-type",
                "brokers",
                "--entity-name",
                NODE_ID,
                "--describe",
                "--all");
        var actual = result.getStdout()
                .lines()
                .map(String::strip)
                .filter(line -> line.startsWith("auto.create.topics.enable="))
                .map(line -> line.split(" ")[0])
                .toList();

        // then
        assertThat(actual).isEqualTo(expected);
    }
}
