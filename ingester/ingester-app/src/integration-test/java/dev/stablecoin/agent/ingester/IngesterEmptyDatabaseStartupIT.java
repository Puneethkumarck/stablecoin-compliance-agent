package dev.stablecoin.agent.ingester;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.client.RestClient;

/**
 * The outbox never touches the database before Flyway has migrated it (spec "Start against an empty database",
 * design D9). Only a newly created database can show that race: the shared one is already migrated.
 */
@ExtendWith(OutputCaptureExtension.class)
class IngesterEmptyDatabaseStartupIT {

    // At 200 ms per poll in the test profile, about five polling cycles.
    private static final Duration POLLING_CYCLES = Duration.ofSeconds(1);

    // An ERROR from a namastack logger (Boot abbreviates io.namastack to i.n.o), or any SQL error.
    private static final Pattern OUTBOX_DATABASE_ERROR = Pattern.compile(
            " ERROR .*(i\\.n\\.o\\.|io\\.namastack)|PSQLException|BadSqlGrammarException|SQLState|SQL state");

    @Test
    void shouldStartHealthyWithMigratedOutboxTablesAndNoOutboxDatabaseErrors(CapturedOutput output)
            throws InterruptedException {
        // given
        var expected = new Startup(
                "UP",
                Set.of("ingester_outbox_record", "ingester_outbox_instance", "ingester_outbox_partition"),
                new AppliedMigration("2", "5 create outbox tables", true),
                List.of(),
                true);

        // when
        Startup actual;
        try (var fresh = FreshDatabaseContext.start()) {
            Thread.sleep(POLLING_CYCLES);
            var jdbcTemplate = fresh.context().getBean(JdbcTemplate.class);
            actual = new Startup(
                    health(fresh),
                    Set.copyOf(jdbcTemplate.queryForList(
                            "SELECT table_name FROM information_schema.tables WHERE table_name LIKE 'ingester\\_outbox\\_%'",
                            String.class)),
                    jdbcTemplate.queryForObject(
                            "SELECT version, description, success FROM flyway_schema_history WHERE version = '2'",
                            (row, rowNumber) -> new AppliedMigration(
                                    row.getString("version"), row.getString("description"), row.getBoolean("success"))),
                    output.getAll()
                            .lines()
                            .filter(OUTBOX_DATABASE_ERROR.asPredicate())
                            .toList(),
                    dependsOnFlyway(fresh, "outboxInstanceRegistry"));
        }

        // then
        assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    }

    // OutboxDatabaseInitializationDetector makes Boot add the Flyway initializer to the bean's dependencies.
    private static boolean dependsOnFlyway(FreshDatabaseContext fresh, String beanName) {
        var dependsOn =
                fresh.context().getBeanFactory().getBeanDefinition(beanName).getDependsOn();
        return dependsOn != null && Arrays.asList(dependsOn).contains("flywayInitializer");
    }

    private static String health(FreshDatabaseContext fresh) {
        var port = fresh.context().getEnvironment().getRequiredProperty("local.management.port");
        return RestClient.create("http://localhost:" + port)
                .get()
                .uri("/actuator/health")
                .retrieve()
                .body(Health.class)
                .status();
    }

    private record Startup(
            String health,
            Set<String> outboxTables,
            AppliedMigration outboxMigration,
            List<String> outboxErrors,
            boolean outboxOrderedAfterFlyway) {}

    private record AppliedMigration(String version, String description, boolean success) {}

    private record Health(String status) {}
}
