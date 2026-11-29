package dev.stablecoin.agent.answering;

import static dev.stablecoin.agent.answering.FullContextIntegrationTest.KAFKA;
import static dev.stablecoin.agent.answering.FullContextIntegrationTest.POSTGRES;

import lombok.SneakyThrows;
import java.sql.DriverManager;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import java.util.function.UnaryOperator;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;

/**
 * The full application started on a database newly created for one test, in the shared PostgreSQL container
 * (design D8, ported from the ingester's), or in the {@link OutagePostgres outage server}. The cached test contexts
 * all share one database and one consumer group; this one is empty when it starts and seen by no other context.
 *
 * <p>Closing it shuts the context down, then drops the database on the server it was created on.
 */
public final class FreshDatabaseContext implements AutoCloseable {

    private static final int POSTGRES_PORT = 5432;

    private final String databaseName;
    private final Server server;
    private final ConfigurableApplicationContext context;

    private FreshDatabaseContext(String databaseName, Server server, ConfigurableApplicationContext context) {
        this.databaseName = databaseName;
        this.server = server;
        this.context = context;
    }

    /**
     * Creates the database in the shared container and starts the application on it with the {@code test} profile.
     *
     * @param properties extra {@code name=value} properties, for example a setting under test
     */
    public static FreshDatabaseContext start(String... properties) {
        return start(sharedServer(), properties);
    }

    /**
     * Creates the database on the outage server through its direct address, and starts the application on its
     * proxied address, so the test can cut the application's database off (#8 design D7). The address is passed as
     * its own value, never as a repeated option.
     *
     * @param properties extra {@code name=value} properties, for example a setting under test
     */
    public static FreshDatabaseContext startBehindProxy(OutagePostgres outage, String... properties) {
        return start(
                new Server(outage.directJdbcUrl(), outage.username(), outage.password(), outage::proxiedJdbcUrl),
                properties);
    }

    private static FreshDatabaseContext start(Server server, String... properties) {
        var databaseName = "answering_fresh_" + UUID.randomUUID().toString().replace("-", "");
        server.execute("CREATE DATABASE " + databaseName);
        try {
            // Command-line arguments, because builder properties are defaults that application.yml overrides.
            var arguments = new ArrayList<>(List.of(
                    "--spring.datasource.url=" + server.applicationJdbcUrl().apply(databaseName),
                    "--spring.datasource.username=" + server.username(),
                    "--spring.datasource.password=" + server.password(),
                    "--spring.kafka.bootstrap-servers=" + KAFKA.getBootstrapServers(),
                    // application.yml serves on 8080, and this context gets no random port of its own (design D8).
                    "--server.port=0"));
            Arrays.stream(properties).map(property -> "--" + property).forEach(arguments::add);
            var context = new SpringApplicationBuilder(AnsweringApplication.class)
                    .profiles("test")
                    .run(arguments.toArray(String[]::new));
            return new FreshDatabaseContext(databaseName, server, context);
        } catch (RuntimeException ex) {
            server.execute("DROP DATABASE IF EXISTS " + databaseName + " WITH (FORCE)");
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
            server.execute("DROP DATABASE IF EXISTS " + databaseName + " WITH (FORCE)");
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

    private static Server sharedServer() {
        return new Server(
                POSTGRES.getJdbcUrl(),
                POSTGRES.getUsername(),
                POSTGRES.getPassword(),
                databaseName -> "jdbc:postgresql://" + POSTGRES.getHost() + ":" + POSTGRES.getMappedPort(POSTGRES_PORT)
                        + "/" + databaseName);
    }

    /**
     * Where the database is created and dropped, and the address the application is given for it.
     *
     * @param adminJdbcUrl a direct address to one of the server's existing databases, for CREATE and DROP
     * @param applicationJdbcUrl the address the application connects to, by database name
     */
    private record Server(
            String adminJdbcUrl, String username, String password, UnaryOperator<String> applicationJdbcUrl) {

        // CREATE and DROP DATABASE cannot run in a transaction; a new JDBC connection is in autocommit mode.
        @SneakyThrows
        void execute(String sql) {
            try (var connection = DriverManager.getConnection(adminJdbcUrl, username, password);
                    var statement = connection.createStatement()) {
                statement.execute(sql);
            }
        }
    }
}
