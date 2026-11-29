package dev.stablecoin.agent.answering.application.config;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.stablecoin.agent.ingester.api.event.SourceFetchFailed;
import java.util.List;
import org.apache.kafka.clients.producer.MockProducer;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.common.serialization.ByteArraySerializer;
import org.apache.kafka.common.serialization.StringSerializer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.kafka.mock.MockProducerFactory;

class DeadLetterKafkaTemplateTest {

    private static final String SOME_KEY = "some-key";
    private static final byte[] SOME_VALUE = "{}".getBytes(UTF_8);
    private static final String DEAD_LETTER_TOPIC = SourceFetchFailed.TOPIC + ".dlt";

    private MockProducer<String, byte[]> producer;
    private DeadLetterKafkaTemplate template;

    @BeforeEach
    void setUp() {
        producer = new MockProducer<>(true, null, new StringSerializer(), new ByteArraySerializer());
        template = new DeadLetterKafkaTemplate(new MockProducerFactory<>(() -> producer));
    }

    @Test
    void shouldRefuseTopicWithoutDltSuffix() {
        // when / then
        assertThatThrownBy(() -> template.send(SourceFetchFailed.TOPIC, SOME_KEY, SOME_VALUE))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Answering sends only to dead-letter topics, not to source.fetch-failed");
        assertThat(producer.history()).isEmpty();
    }

    @Test
    void shouldRefuseRawProducerAccess() {
        // when / then
        assertThatThrownBy(() -> template.execute(raw -> null)).isInstanceOf(UnsupportedOperationException.class);
        assertThatThrownBy(() -> template.executeInTransaction(operations -> null))
                .isInstanceOf(UnsupportedOperationException.class);
    }

    @Test
    void shouldSendToDltTopic() {
        // given
        var expected = List.of(new ProducerRecord<>(DEAD_LETTER_TOPIC, SOME_KEY, SOME_VALUE));

        // when
        template.send(DEAD_LETTER_TOPIC, SOME_KEY, SOME_VALUE).join();

        // then
        assertThat(producer.history()).usingRecursiveComparison().isEqualTo(expected);
    }
}
