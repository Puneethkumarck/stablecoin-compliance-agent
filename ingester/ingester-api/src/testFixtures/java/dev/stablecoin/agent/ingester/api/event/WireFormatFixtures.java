package dev.stablecoin.agent.ingester.api.event;

import static java.nio.charset.StandardCharsets.UTF_8;
import static lombok.AccessLevel.PRIVATE;

import lombok.NoArgsConstructor;
import lombok.SneakyThrows;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Properties;

/**
 * The committed wire format of the ingester's event records, captured from a real record (design D10). Answering's
 * tests replay it, so the files change only by a deliberate edit when the wire format changes.
 *
 * <p>Each record lives in {@code wire-format/<topic>/}: {@code record.properties} holds the topic, the key and every
 * header as {@code header.<name>}, and {@code value.json} holds the value bytes exactly as sent. Git keeps those files
 * byte for byte ({@code .gitattributes}), and the value is read with no trimming.
 */
@NoArgsConstructor(access = PRIVATE)
public final class WireFormatFixtures {

    private static final String HEADER_PREFIX = "header.";

    /** The record {@link IngesterEventFixtures#SOME_SOURCE_FETCH_FAILED} becomes on the wire. */
    public static WireRecord sourceFetchFailed() {
        return load("wire-format/" + SourceFetchFailed.TOPIC);
    }

    @SneakyThrows
    private static WireRecord load(String directory) {
        var properties = new Properties();
        try (var reader = new InputStreamReader(open(directory + "/record.properties"), UTF_8)) {
            properties.load(reader);
        }
        var headers = new HashMap<String, byte[]>();
        properties.stringPropertyNames().stream()
                .filter(name -> name.startsWith(HEADER_PREFIX))
                .forEach(name -> headers.put(
                        name.substring(HEADER_PREFIX.length()),
                        properties.getProperty(name).getBytes(UTF_8)));
        byte[] value;
        try (var stream = open(directory + "/value.json")) {
            value = stream.readAllBytes();
        }
        return new WireRecord(
                properties.getProperty("topic"), properties.getProperty("key"), Map.copyOf(headers), value);
    }

    private static InputStream open(String resource) {
        return Objects.requireNonNull(
                WireFormatFixtures.class.getClassLoader().getResourceAsStream(resource),
                () -> "Missing wire-format fixture on the classpath: " + resource);
    }
}
