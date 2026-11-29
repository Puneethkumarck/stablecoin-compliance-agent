package dev.stablecoin.agent.ingester.infrastructure.messaging;

import static dev.stablecoin.agent.ingester.api.event.IngesterEventFixtures.SOME_SOURCE_FETCH_FAILED;
import static org.awaitility.Awaitility.await;

import dev.stablecoin.agent.ingester.FreshDatabaseContext;
import dev.stablecoin.agent.ingester.KafkaTopicReader;
import dev.stablecoin.agent.ingester.OutageKafka;
import dev.stablecoin.agent.ingester.api.event.OfficialSource;
import dev.stablecoin.agent.ingester.api.event.SourceFetchFailed;
import dev.stablecoin.agent.ingester.domain.port.EventPublisher;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Predicate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * The application on its own database, sending through {@link OutageKafka}'s proxy, with a reader on the broker's
 * direct address (#6 design D7). The setup order matters: the context starts while Kafka is reachable, so it creates
 * the topic (auto-creation is off), and the reader opens on the existing topic, before any test cuts Kafka off.
 *
 * <p>Closing it restores the broker, then closes the reader and the context.
 */
final class OutboxOutage implements AutoCloseable {

    /** How long a condition on the outbox rows is waited for while Kafka is cut off. */
    static final Duration ROW_TIMEOUT = Duration.ofSeconds(60);

    // A send during the cut fails in about a second, and the delivery timeout stays below the send wait (design D2).
    private static final String[] SHORT_PRODUCER_TIMEOUTS = {
        "spring.kafka.producer.properties.max.block.ms=1000",
        "spring.kafka.producer.properties.request.timeout.ms=1000",
        "spring.kafka.producer.properties.delivery.timeout.ms=1500",
        "sca.outbox.send-timeout=3s"
    };

    private final OutageKafka kafka;
    private final FreshDatabaseContext fresh;
    private final KafkaTopicReader topic;

    private OutboxOutage(OutageKafka kafka, FreshDatabaseContext fresh, KafkaTopicReader topic) {
        this.kafka = kafka;
        this.fresh = fresh;
        this.topic = topic;
    }

    /** Starts the context and opens the reader, with Kafka reachable. */
    static OutboxOutage start(String... properties) {
        var kafka = OutageKafka.get();
        var arguments = new ArrayList<>(List.of(SHORT_PRODUCER_TIMEOUTS));
        arguments.addAll(List.of(properties));
        var fresh =
                FreshDatabaseContext.startWithKafka(kafka.proxiedBootstrapServers(), arguments.toArray(String[]::new));
        try {
            return new OutboxOutage(
                    kafka, fresh, KafkaTopicReader.fromEnd(kafka.directBootstrapServers(), SourceFetchFailed.TOPIC));
        } catch (RuntimeException ex) {
            fresh.close();
            throw ex;
        }
    }

    /** A {@code source.fetch-failed} event with an Official source no other test uses. */
    static SourceFetchFailed uniqueEvent(String reason) {
        return uniqueEvent(new OfficialSource("test-" + UUID.randomUUID()), reason);
    }

    static SourceFetchFailed uniqueEvent(OfficialSource officialSource, String reason) {
        return SOME_SOURCE_FETCH_FAILED.toBuilder()
                .officialSource(officialSource)
                .reason(reason)
                .build();
    }

    void cutOff() {
        kafka.cutOff();
    }

    void restore() {
        kafka.restore();
    }

    /** Publishes in its own committed transaction. */
    void publish(SourceFetchFailed event) {
        var publisher = fresh.context().getBean(EventPublisher.class);
        fresh.context().getBean(TransactionTemplate.class).executeWithoutResult(status -> publisher.publish(event));
    }

    /** The key's outbox rows, oldest first. */
    List<OutboxRow> rows(String key) {
        return fresh.context()
                .getBean(JdbcTemplate.class)
                .query(
                        "SELECT id, status, failure_count FROM ingester_outbox_record WHERE record_key = ?"
                                + " ORDER BY created_at, id",
                        (row, index) -> new OutboxRow(
                                row.getString("id"), row.getString("status"), row.getInt("failure_count")),
                        key);
    }

    /** Waits until the key's rows match, and returns them. */
    List<OutboxRow> awaitRows(String key, Predicate<List<OutboxRow>> condition) {
        await().atMost(ROW_TIMEOUT).pollInterval(Duration.ofMillis(100)).until(() -> rows(key), condition);
        return rows(key);
    }

    KafkaTopicReader topic() {
        return topic;
    }

    FreshDatabaseContext fresh() {
        return fresh;
    }

    @Override
    public void close() {
        try {
            kafka.restore();
        } finally {
            try {
                topic.close();
            } finally {
                fresh.close();
            }
        }
    }

    record OutboxRow(String id, String status, int failureCount) {}
}
