package dev.stablecoin.agent.ingester.api.event;

import lombok.Builder;
import java.time.Instant;

/**
 * An Official source could not be fetched (system design §3.2). Source events are keyed by Official source.
 *
 * @param officialSource the source whose fetch failed
 * @param failedAt when the fetch failed
 * @param reason why it failed, as free text for the Daily summary
 */
@Builder(toBuilder = true)
public record SourceFetchFailed(OfficialSource officialSource, Instant failedAt, String reason)
        implements IngesterEvent {

    public static final String TOPIC = "source.fetch-failed";
}
