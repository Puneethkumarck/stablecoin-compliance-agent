package dev.stablecoin.agent.answering;

import static dev.stablecoin.agent.answering.TestContainerSupport.createTopics;
import static dev.stablecoin.agent.answering.TestContainerSupport.kafka;
import static dev.stablecoin.agent.answering.TestContainerSupport.postgres;
import static dev.stablecoin.agent.answering.TestContainerSupport.registerKafkaProperties;
import static dev.stablecoin.agent.answering.TestContainerSupport.registerPostgresProperties;
import static dev.stablecoin.agent.answering.TestContainerSupport.startAll;
import static org.springframework.boot.test.context.SpringBootTest.WebEnvironment.RANDOM_PORT;

import dev.stablecoin.agent.ingester.api.event.SourceFetchFailed;
import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.kafka.KafkaContainer;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * Base class for every integration and business test: the full context against real PostgreSQL with pgvector and
 * a real Kafka broker, both started once per JVM (testing-standards §8, design D13).
 */
@SuppressWarnings("resource")
@SpringBootTest(webEnvironment = RANDOM_PORT)
@ActiveProfiles("test")
public abstract class FullContextIntegrationTest {

    protected static final PostgreSQLContainer POSTGRES = postgres("answering_test");
    protected static final KafkaContainer KAFKA = kafka();

    // The ingester's placeholder partition count and replication (#5, design D8), so keys spread as in production.
    private static final int PARTITIONS = 3;
    private static final short REPLICAS = 1;

    static {
        startAll(POSTGRES, KAFKA);
        createTopics(KAFKA, new NewTopic(SourceFetchFailed.TOPIC, PARTITIONS, REPLICAS));
    }

    @DynamicPropertySource
    static void configureProperties(DynamicPropertyRegistry registry) {
        registerPostgresProperties(registry, POSTGRES);
        registerKafkaProperties(registry, KAFKA);
    }
}
