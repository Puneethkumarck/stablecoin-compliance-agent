package dev.stablecoin.agent.answering.application.config;

import io.micrometer.observation.Observation;
import java.util.concurrent.CompletableFuture;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.core.ProducerFactory;
import org.springframework.kafka.support.SendResult;

/**
 * Answering's only Kafka sender, which sends only to dead-letter topics (system design §18, #8 design D5). Every
 * {@code send*} method reaches {@link #doSend}, which refuses any other topic before anything reaches the producer.
 * The callbacks that would hand out the raw producer are refused outright.
 */
final class DeadLetterKafkaTemplate extends KafkaTemplate<String, byte[]> {

    static final String DEAD_LETTER_SUFFIX = ".dlt";

    DeadLetterKafkaTemplate(ProducerFactory<String, byte[]> producerFactory) {
        super(producerFactory);
    }

    @Override
    protected CompletableFuture<SendResult<String, byte[]>> doSend(
            ProducerRecord<String, byte[]> producerRecord, Observation observation) {
        if (!producerRecord.topic().endsWith(DEAD_LETTER_SUFFIX)) {
            throw new IllegalArgumentException(
                    "Answering sends only to dead-letter topics, not to " + producerRecord.topic());
        }
        return super.doSend(producerRecord, observation);
    }

    @Override
    public <T> T execute(ProducerCallback<String, byte[], T> callback) {
        throw new UnsupportedOperationException("Answering's Kafka sender offers no raw producer access");
    }

    @Override
    public <T> T executeInTransaction(OperationsCallback<String, byte[], T> callback) {
        throw new UnsupportedOperationException("Answering's Kafka sender offers no raw producer access");
    }
}
