package dev.stablecoin.agent.answering;

import static lombok.AccessLevel.PRIVATE;

import lombok.NoArgsConstructor;
import lombok.SneakyThrows;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.apache.kafka.clients.admin.AdminClient;
import org.apache.kafka.clients.admin.AdminClientConfig;
import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.testcontainers.kafka.KafkaContainer;
import org.testcontainers.lifecycle.Startable;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

/**
 * Factories and lifecycle for the Testcontainers the full-context tests share (testing-standards §8, design D13).
 * The images must equal the ones in the root compose.yaml; ComposeImagesTest fails the build when they drift.
 */
@NoArgsConstructor(access = PRIVATE)
public final class TestContainerSupport {

    /** PostgreSQL 19 with pgvector 0.8.7 (PRD §9). The plain postgres image has no vector extension. */
    public static final String POSTGRES_IMAGE = "pgvector/pgvector:0.8.7-pg19";

    /** Single-node KRaft broker, matching the Boot-managed Kafka client (PRD §9). */
    public static final String KAFKA_IMAGE = "apache/kafka:4.4.0";

    /** Test-only: the proxy the outage tests cut the database off with, as the ingester's (PRD §9, #8 design D7). */
    public static final String TOXIPROXY_IMAGE = "ghcr.io/shopify/toxiproxy:2.13.0";

    public static PostgreSQLContainer postgres(String databaseName) {
        var image = DockerImageName.parse(POSTGRES_IMAGE).asCompatibleSubstituteFor("postgres");
        return new PostgreSQLContainer(image)
                .withDatabaseName(databaseName)
                .withUsername("test")
                .withPassword("test");
    }

    /**
     * Topic auto-creation is off, as in the local runtime, so a topic exists only because its writer created it.
     * Kafka's default is on, which would let a test pass without the topic ever being created.
     */
    public static KafkaContainer kafka() {
        return new KafkaContainer(DockerImageName.parse(KAFKA_IMAGE))
                .withEnv("KAFKA_AUTO_CREATE_TOPICS_ENABLE", "false");
    }

    /** Starts the containers once per JVM. If one fails, the ones already started are stopped. */
    public static void startAll(Startable... containers) {
        var started = new ArrayList<Startable>();
        for (var container : containers) {
            try {
                container.start();
                started.add(container);
            } catch (RuntimeException ex) {
                stopAll(started);
                throw ex;
            }
        }
        Runtime.getRuntime().addShutdownHook(new Thread(() -> stopAll(List.of(containers))));
    }

    /**
     * Creates topics on the test broker. Answering doesn't create the ingester's topics (the writer owns its topic),
     * and auto-creation is off, so the tests create them before any context starts (design D7).
     */
    @SneakyThrows
    public static void createTopics(KafkaContainer kafka, NewTopic... topics) {
        try (var admin =
                AdminClient.create(Map.of(AdminClientConfig.BOOTSTRAP_SERVERS_CONFIG, kafka.getBootstrapServers()))) {
            admin.createTopics(List.of(topics)).all().get();
        }
    }

    public static void registerPostgresProperties(DynamicPropertyRegistry registry, PostgreSQLContainer postgres) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
    }

    public static void registerKafkaProperties(DynamicPropertyRegistry registry, KafkaContainer kafka) {
        registry.add("spring.kafka.bootstrap-servers", kafka::getBootstrapServers);
    }

    private static void stopAll(List<Startable> containers) {
        containers.forEach(Startable::stop);
    }
}
