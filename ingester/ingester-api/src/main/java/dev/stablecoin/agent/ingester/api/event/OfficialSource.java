package dev.stablecoin.agent.ingester.api.event;

/**
 * The Official source a text is fetched from, named by a stable slug such as {@code eu-cellar}. The registry of
 * sources arrives with E2.
 *
 * <p>On the wire it is a nested object, {@code {"id":"eu-cellar"}}, frozen by the wire-format fixture.
 *
 * @param id the source's stable slug
 */
public record OfficialSource(String id) {

    public OfficialSource {
        if (id == null || id.isBlank()) {
            throw new IllegalArgumentException(
                    "Official source id must not be blank, but was: " + (id == null ? "null" : "'" + id + "'"));
        }
    }
}
