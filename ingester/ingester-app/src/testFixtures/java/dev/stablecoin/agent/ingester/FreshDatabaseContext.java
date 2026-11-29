package dev.stablecoin.agent.ingester;

import static dev.stablecoin.agent.ingester.FullContextIntegrationTest.KAFKA;
import static dev.stablecoin.agent.ingester.FullContextIntegrationTest.POSTGRES;

import lombok.SneakyThrows;
import java.sql.DriverManager;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;

/**
 * The full application started on a database newly created for one test, in the shared PostgreSQL container
 * (design D9, D12). The cached test contexts all share one database, which earlier contexts have already migrated and
 * whose outbox rows any of their pollers may drain; this one is empty when it starts and seen by no other context.
 *
 * <p>Closing it shuts the context down, then drops the database.
 */
public final class FreshDatabaseContext implements AutoCloseable {

    private static final int POSTGRES_PORT = 5432;

    private final String databaseName;
    private final ConfigurableApplicationContext context;

    private FreshDatabaseContext(String databaseName, ConfigurableApplicationContext context) {
        this.databaseName = databaseName;
        this.context = context;
    }

    /**
     * Creates the database and starts the application on it with the {@code test} profile.
     *
     * @param properties extra {@code name=value} properties, for example a setting under test
     */
    public static FreshDatabaseContext start(String... properties) {
        return startWithKafka(KAFKA.getBootstrapServers(), properties);
    }

    /**
     * Like {@link #start(String...)}, on another broker, for example {@link OutageKafka}'s proxied address. The
     * address can't be passed as one of the properties: a repeated command-line option is joined with the first, not
     * put in its place (#6 design D6).
     */
    public static FreshDatabaseContext startWithKafka(String bootstrapServers, String... properties) {
        var databaseName = "ingester_fresh_" + UUID.randomUUID().toString().replace("-", "");
        execute("CREATE DATABASE " + databaseName);
        try {
            // Command-line arguments, because builder properties are defaults that application.yml overrides.
            var arguments = new ArrayList<>(List.of(
                    "--spring.datasource.url=" + jdbcUrl(databaseName),
                    "--spring.datasource.username=" + POSTGRES.getUsername(),
                    "--spring.datasource.password=" + POSTGRES.getPassword(),
                    "--spring.kafka.bootstrap-servers=" + bootstrapServers));
            Arrays.stream(properties).map(property -> "--" + property).forEach(arguments::add);
            var context = new SpringApplicationBuilder(IngesterApplication.class)
                    .profiles("test")
                    .run(arguments.toArray(String[]::new));
            return new FreshDatabaseContext(databaseName, context);
        } catch (RuntimeException ex) {
            execute("DROP DATABASE IF EXISTS " + databaseName + " WITH (FORCE)");
            throw ex;
        }
    }

    public String databaseName() {
        return databaseName;
    }

    public ConfigurableApplicationContext context() {
        return context;
    }

    @Override
    public void close() {
        try {
            context.close();
        } finally {
            execute("DROP DATABASE IF EXISTS " + databaseName + " WITH (FORCE)");
        }
    }

    /** Whether a database of that name exists in the shared container. */
    @SneakyThrows
    public static boolean exists(String databaseName) {
        try (var connection = DriverManager.getConnection(
                        POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
                var statement = connection.prepareStatement("SELECT 1 FROM pg_database WHERE datname = ?")) {
            statement.setString(1, databaseName);
            try (var result = statement.executeQuery()) {
                return result.next();
            }
        }
    }

    private static String jdbcUrl(String databaseName) {
        return "jdbc:postgresql://" + POSTGRES.getHost() + ":" + POSTGRES.getMappedPort(POSTGRES_PORT) + "/"
                + databaseName;
    }

    // CREATE and DROP DATABASE cannot run in a transaction; a new JDBC connection is in autocommit mode.
    @SneakyThrows
    private static void execute(String sql) {
        try (var connection = DriverManager.getConnection(
                        POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
                var statement = connection.createStatement()) {
            statement.execute(sql);
        }
    }
}
