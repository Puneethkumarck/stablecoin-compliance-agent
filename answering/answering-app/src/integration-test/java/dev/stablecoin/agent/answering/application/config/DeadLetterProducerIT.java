package dev.stablecoin.agent.answering.application.config;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.stablecoin.agent.answering.FullContextIntegrationTest;
import dev.stablecoin.agent.ingester.api.event.SourceFetchFailed;
import lombok.SneakyThrows;
import java.util.List;
import java.util.Map;
import org.apache.kafka.clients.admin.AdminClient;
import org.apache.kafka.clients.admin.AdminClientConfig;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;
import org.springframework.kafka.core.KafkaTemplate;

/**
 * Answering produces only to dead-letter topics, and creates the one it writes (#8 design D4, D5, D7). The test
 * broker has auto-creation off, and {@link FullContextIntegrationTest} creates only {@code source.fetch-failed}, so
 * only Answering can have created {@code source.fetch-failed.dlt}.
 */
class DeadLetterProducerIT extends FullContextIntegrationTest {

    private static final String DEAD_LETTER_TOPIC = SourceFetchFailed.TOPIC + ".dlt";

    @Autowired
    private ApplicationContext context;

    @Test
    @SuppressWarnings("unchecked")
    void shouldOfferOnlySenderThatRefusesEventTopic() {
        // given
        var templates = context.getBeansOfType(KafkaTemplate.class);
        assertThat(templates).hasSize(1);
        var template =
                (KafkaTemplate<String, byte[]>) templates.values().iterator().next();

        // when / then
        assertThatThrownBy(() -> template.send(SourceFetchFailed.TOPIC, "some-key", "{}".getBytes(UTF_8)))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @SneakyThrows
    void shouldCreateDeadLetterTopicAtStartup() {
        // given
        var expected = Map.of(DEAD_LETTER_TOPIC, 1);

        // when
        Map<String, Integer> actual;
        try (var admin =
                AdminClient.create(Map.of(AdminClientConfig.BOOTSTRAP_SERVERS_CONFIG, KAFKA.getBootstrapServers()))) {
            actual = Map.of(
                    DEAD_LETTER_TOPIC,
                    admin.describeTopics(List.of(DEAD_LETTER_TOPIC))
                            .allTopicNames()
                            .get()
                            .get(DEAD_LETTER_TOPIC)
                            .partitions()
                            .size());
        }

        // then
        assertThat(actual).isEqualTo(expected);
    }
}
