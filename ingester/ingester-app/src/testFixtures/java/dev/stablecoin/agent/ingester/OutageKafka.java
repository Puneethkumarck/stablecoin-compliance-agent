package dev.stablecoin.agent.ingester;

import static dev.stablecoin.agent.ingester.TestContainerSupport.TOXIPROXY_IMAGE;
import static dev.stablecoin.agent.ingester.TestContainerSupport.kafka;

import eu.rekawek.toxiproxy.Proxy;
import eu.rekawek.toxiproxy.ToxiproxyClient;
import lombok.SneakyThrows;
import org.testcontainers.containers.Network;
import org.testcontainers.kafka.KafkaContainer;
import org.testcontainers.toxiproxy.ToxiproxyContainer;

/**
 * A Kafka broker that a test can cut off and restore while clients keep the same address (#6 design D5). Clients
 * reach it through a Toxiproxy, and the broker advertises the proxy's address, so every connection, including the
 * ones metadata hands out, passes through the cut. It is separate from the broker the other tests share, which an
 * outage would otherwise break, and is started once per JVM, by the first test that asks for it.
 *
 * <p>Tests read what arrived on the {@link #directBootstrapServers() direct} address, which the cut never touches.
 * Restore in a {@code finally}, so a failing test never leaves the broker cut off for the next one.
 */
public final class OutageKafka {

    private static final int PROXY_PORT = 8666;
    private static final String BROKER_ALIAS = "kafka";
    private static final String PROXIED_LISTENER = BROKER_ALIAS + ":19092";

    private static OutageKafka instance;

    private final KafkaContainer kafka;
    private final ToxiproxyContainer toxiproxy;
    private final Proxy proxy;

    private OutageKafka(KafkaContainer kafka, ToxiproxyContainer toxiproxy, Proxy proxy) {
        this.kafka = kafka;
        this.toxiproxy = toxiproxy;
        this.proxy = proxy;
    }

    public static synchronized OutageKafka get() {
        if (instance == null) {
            instance = start();
        }
        return instance;
    }

    /** The address the application under test uses; it fails while the broker is cut off. */
    public String proxiedBootstrapServers() {
        return toxiproxy.getHost() + ":" + toxiproxy.getMappedPort(PROXY_PORT);
    }

    /** The broker's own address, for reading what arrived; the cut never touches it. */
    public String directBootstrapServers() {
        return kafka.getBootstrapServers();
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

    // Toxiproxy starts first: Kafka resolves its advertised listener, which reads the proxy's mapped port, while it
    // starts. A proxy may exist before its upstream does.
    @SuppressWarnings("resource")
    @SneakyThrows
    private static OutageKafka start() {
        var network = Network.newNetwork();
        var toxiproxy = new ToxiproxyContainer(TOXIPROXY_IMAGE).withNetwork(network);
        var kafka = kafka().withNetwork(network)
                .withNetworkAliases(BROKER_ALIAS)
                .withListener(PROXIED_LISTENER, () -> toxiproxy.getHost() + ":" + toxiproxy.getMappedPort(PROXY_PORT));
        try {
            toxiproxy.start();
            var proxy = new ToxiproxyClient(toxiproxy.getHost(), toxiproxy.getControlPort())
                    .createProxy(BROKER_ALIAS, "0.0.0.0:" + PROXY_PORT, PROXIED_LISTENER);
            kafka.start();
            Runtime.getRuntime().addShutdownHook(new Thread(() -> stop(kafka, toxiproxy, network)));
            return new OutageKafka(kafka, toxiproxy, proxy);
        } catch (Exception ex) {
            stop(kafka, toxiproxy, network);
            throw ex;
        }
    }

    private static void stop(KafkaContainer kafka, ToxiproxyContainer toxiproxy, Network network) {
        kafka.stop();
        toxiproxy.stop();
        network.close();
    }
}
