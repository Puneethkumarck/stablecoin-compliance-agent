package dev.stablecoin.agent.ingester.api.event;

import static lombok.AccessLevel.PRIVATE;

import lombok.NoArgsConstructor;
import java.time.Instant;

/** Fixed ingester events. The values are fixed so that the wire-format fixture's value bytes are reproducible. */
@NoArgsConstructor(access = PRIVATE)
public final class IngesterEventFixtures {

    public static final OfficialSource SOME_OFFICIAL_SOURCE = new OfficialSource("eu-cellar");

    public static final Instant SOME_FAILED_AT = Instant.parse("2026-11-20T09:30:00Z");

    public static final SourceFetchFailed SOME_SOURCE_FETCH_FAILED = SourceFetchFailed.builder()
            .officialSource(SOME_OFFICIAL_SOURCE)
            .failedAt(SOME_FAILED_AT)
            .reason("Connection timed out after 30 s")
            .build();
}
