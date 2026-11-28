package dev.stablecoin.agent.ingester;

import static dev.stablecoin.agent.ingester.TestContainerSupport.kafka;
import static dev.stablecoin.agent.ingester.TestContainerSupport.postgres;
import static dev.stablecoin.agent.ingester.TestContainerSupport.registerKafkaProperties;
import static dev.stablecoin.agent.ingester.TestContainerSupport.registerPostgresProperties;
import static dev.stablecoin.agent.ingester.TestContainerSupport.startAll;
import static org.springframework.boot.test.context.SpringBootTest.WebEnvironment.DEFINED_PORT;

import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.kafka.KafkaContainer;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * Base class for every integration and business test: the full context against real PostgreSQL with pgvector and
 * a real Kafka broker, both started once per JVM (testing-standards §8, design D13).
 *
 * <p>{@code DEFINED_PORT} keeps the ingester's {@code server.port: -1}, which {@code RANDOM_PORT} would replace with
 * 0. The test profile puts the management server on a free port instead (design D9).
 */
@SuppressWarnings("resource")
@SpringBootTest(webEnvironment = DEFINED_PORT)
@ActiveProfiles("test")
public abstract class FullContextIntegrationTest {

    protected static final PostgreSQLContainer POSTGRES = postgres("ingester_test");
    protected static final KafkaContainer KAFKA = kafka();

    static {
        startAll(POSTGRES, KAFKA);
    }

    @DynamicPropertySource
    static void configureProperties(DynamicPropertyRegistry registry) {
        registerPostgresProperties(registry, POSTGRES);
        registerKafkaProperties(registry, KAFKA);
    }
}
