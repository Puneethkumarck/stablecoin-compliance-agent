package dev.stablecoin.agent.answering;

import static dev.stablecoin.agent.answering.TestContainerSupport.TOXIPROXY_IMAGE;
import static dev.stablecoin.agent.answering.TestContainerSupport.postgres;

import eu.rekawek.toxiproxy.Proxy;
import eu.rekawek.toxiproxy.ToxiproxyClient;
import lombok.SneakyThrows;
import org.testcontainers.containers.Network;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.toxiproxy.ToxiproxyContainer;

/**
 * A PostgreSQL server that a test can cut off and restore while the application keeps the same address (#8 design
 * D7), built like the ingester's {@code OutageKafka}. The application reaches it through a Toxiproxy; the test reads
 * through the {@link #directJdbcUrl(String) direct} address, which the cut never touches. It is separate from the
 * database the other tests share, which an outage would otherwise break, and is started once per JVM, by the first
 * test that asks for it.
 *
 * <p>Cutting the network, rather than pausing the container, makes JDBC fail instead of hang, so the consumer's
 * retry path runs. Restore in a {@code finally}, so a failing test never leaves the database cut off.
 */
public final class OutagePostgres {

    private static final int PROXY_PORT = 8666;
    private static final int POSTGRES_PORT = 5432;
    private static final String POSTGRES_ALIAS = "outage-postgres";

    private static OutagePostgres instance;

    private final PostgreSQLContainer postgres;
    private final ToxiproxyContainer toxiproxy;
    private final Proxy proxy;

    private OutagePostgres(PostgreSQLContainer postgres, ToxiproxyContainer toxiproxy, Proxy proxy) {
        this.postgres = postgres;
        this.toxiproxy = toxiproxy;
        this.proxy = proxy;
    }

    public static synchronized OutagePostgres get() {
        if (instance == null) {
            instance = start();
        }
        return instance;
    }

    /** The address the application under test uses; it fails while the database is cut off. */
    public String proxiedJdbcUrl(String databaseName) {
        return "jdbc:postgresql://" + toxiproxy.getHost() + ":" + toxiproxy.getMappedPort(PROXY_PORT) + "/"
                + databaseName;
    }

    /** The server's own address, for creating databases and reading rows; the cut never touches it. */
    public String directJdbcUrl(String databaseName) {
        return "jdbc:postgresql://" + postgres.getHost() + ":" + postgres.getMappedPort(POSTGRES_PORT) + "/"
                + databaseName;
    }

    /** The server's own address for its default database. */
    public String directJdbcUrl() {
        return postgres.getJdbcUrl();
    }

    public String username() {
        return postgres.getUsername();
    }

    public String password() {
        return postgres.getPassword();
    }

    /** Drops every open connection through the proxy and refuses new ones. */
    @SneakyThrows
    public void cutOff() {
        proxy.disable();
    }

    @SneakyThrows
    public void restore() {
        proxy.enable();
    }

    @SuppressWarnings("resource")
    @SneakyThrows
    private static OutagePostgres start() {
        var network = Network.newNetwork();
        var toxiproxy = new ToxiproxyContainer(TOXIPROXY_IMAGE).withNetwork(network);
        var postgres = postgres("answering_outage").withNetwork(network).withNetworkAliases(POSTGRES_ALIAS);
        try {
            postgres.start();
            toxiproxy.start();
            var proxy = new ToxiproxyClient(toxiproxy.getHost(), toxiproxy.getControlPort())
                    .createProxy(POSTGRES_ALIAS, "0.0.0.0:" + PROXY_PORT, POSTGRES_ALIAS + ":" + POSTGRES_PORT);
            Runtime.getRuntime().addShutdownHook(new Thread(() -> stop(postgres, toxiproxy, network)));
            return new OutagePostgres(postgres, toxiproxy, proxy);
        } catch (Exception ex) {
            stop(postgres, toxiproxy, network);
            throw ex;
        }
    }

    private static void stop(PostgreSQLContainer postgres, ToxiproxyContainer toxiproxy, Network network) {
        toxiproxy.stop();
        postgres.stop();
        network.close();
    }
}
