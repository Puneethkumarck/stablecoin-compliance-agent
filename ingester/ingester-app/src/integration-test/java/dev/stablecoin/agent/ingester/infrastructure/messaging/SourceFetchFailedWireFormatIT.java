package dev.stablecoin.agent.ingester.infrastructure.messaging;

import static dev.stablecoin.agent.ingester.api.event.IngesterEventFixtures.SOME_SOURCE_FETCH_FAILED;
import static java.nio.charset.StandardCharsets.UTF_8;
import static org.assertj.core.api.Assertions.assertThat;

import dev.stablecoin.agent.ingester.FullContextIntegrationTest;
import dev.stablecoin.agent.ingester.KafkaTopicReader;
import dev.stablecoin.agent.ingester.api.event.EventHeaders;
import dev.stablecoin.agent.ingester.api.event.SourceFetchFailed;
import dev.stablecoin.agent.ingester.api.event.WireFormatFixtures;
import dev.stablecoin.agent.ingester.api.event.WireRecord;
import dev.stablecoin.agent.ingester.domain.port.EventPublisher;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.TreeSet;
import java.util.UUID;
import java.util.stream.Collectors;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * The live source.fetch-failed record matches the committed wire-format fixture that Answering replays (design D10).
 * On a mismatch the live record is written to build/wire-format/, so updating the fixture is a deliberate edit.
 */
class SourceFetchFailedWireFormatIT extends FullContextIntegrationTest {

    private static final Path LIVE_RECORD_DIRECTORY = Path.of("build", "wire-format", SourceFetchFailed.TOPIC);

    @Autowired
    private EventPublisher eventPublisher;

    @Autowired
    private TransactionTemplate transactionTemplate;

    @Test
    void shouldMatchCommittedWireFormatFixture() throws IOException {
        // given
        var fixture = WireFormatFixtures.sourceFetchFailed();
        var expected = comparable(fixture);

        // when
        WireRecord live;
        try (var topic = KafkaTopicReader.fromEnd(KAFKA.getBootstrapServers(), SourceFetchFailed.TOPIC)) {
            transactionTemplate.executeWithoutResult(status -> eventPublisher.publish(SOME_SOURCE_FETCH_FAILED));
            live = wireRecord(topic.awaitRecords(fixture.key(), 1).getFirst());
        }
        var actual = comparable(live);
        if (!actual.equals(expected)) {
            writeLiveRecord(live);
        }

        // then
        assertThat(actual)
                .as(
                        "live record differs from the fixture; it was written to %s",
                        LIVE_RECORD_DIRECTORY.toAbsolutePath())
                .usingRecursiveComparison()
                .isEqualTo(expected);
    }

    private static WireRecord wireRecord(ConsumerRecord<String, byte[]> record) {
        var headers = new HashMap<String, byte[]>();
        record.headers().forEach(header -> headers.put(header.key(), header.value()));
        return new WireRecord(record.topic(), record.key(), Map.copyOf(headers), record.value());
    }

    /**
     * Everything a consumer relies on, byte for byte, except the event id's value, which is fresh on every publish:
     * only its form is compared.
     */
    private static Comparable comparable(WireRecord record) {
        var typeId = record.headers().get("__TypeId__");
        return new Comparable(
                record.topic(),
                record.key(),
                new TreeSet<>(record.headers().keySet()),
                isUuid(record.headers().get(EventHeaders.EVENT_ID)),
                typeId == null ? null : new String(typeId, UTF_8),
                new String(record.value(), UTF_8));
    }

    private static boolean isUuid(byte[] value) {
        if (value == null) {
            return false;
        }
        var text = new String(value, UTF_8);
        try {
            return UUID.fromString(text).toString().equals(text);
        } catch (IllegalArgumentException ex) {
            return false;
        }
    }

    private static void writeLiveRecord(WireRecord live) throws IOException {
        Files.createDirectories(LIVE_RECORD_DIRECTORY);
        var properties = live.headers().entrySet().stream()
                .sorted(Map.Entry.comparingByKey())
                .map(header -> "header." + header.getKey() + "=" + new String(header.getValue(), UTF_8))
                .collect(Collectors.joining("\n", "topic=" + live.topic() + "\nkey=" + live.key() + "\n", "\n"));
        Files.writeString(LIVE_RECORD_DIRECTORY.resolve("record.properties"), properties, UTF_8);
        Files.write(LIVE_RECORD_DIRECTORY.resolve("value.json"), live.value());
    }

    // The value is compared as UTF-8 text, which is equal exactly when the bytes are and reads better in a diff.
    private record Comparable(
            String topic,
            String key,
            TreeSet<String> headerNames,
            boolean eventIdIsUuid,
            String typeId,
            String value) {}
}
