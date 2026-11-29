package dev.stablecoin.agent.answering.domain.model;

import static dev.stablecoin.agent.ingester.api.event.IngesterEventFixtures.SOME_SOURCE_FETCH_FAILED;
import static lombok.AccessLevel.PRIVATE;

import dev.stablecoin.agent.ingester.api.event.SourceFetchFailed;
import lombok.NoArgsConstructor;
import java.time.Instant;
import java.util.UUID;

/** Fixed inbox values for the tests: the ingester's fixed {@code source.fetch-failed} event, as consumed. */
@NoArgsConstructor(access = PRIVATE)
public final class InboxEventFixtures {

    public static final UUID SOME_EVENT_ID = UUID.fromString("5f0c2a7e-8b4d-4e1a-9c3f-2d6b8a1e4f70");

    public static final Instant SOME_RECEIVED_AT = Instant.parse("2026-11-20T09:30:05Z");

    public static final RecordInboxEventCommand SOME_RECORD_INBOX_EVENT_COMMAND = RecordInboxEventCommand.builder()
            .eventId(SOME_EVENT_ID)
            .topic(SourceFetchFailed.TOPIC)
            .recordKey(SOME_SOURCE_FETCH_FAILED.officialSource().id())
            .partition(1)
            .offset(42L)
            .payload(SOME_SOURCE_FETCH_FAILED)
            .build();

    public static final InboxEvent SOME_INBOX_EVENT = InboxEvent.builder()
            .eventId(SOME_EVENT_ID)
            .topic(SourceFetchFailed.TOPIC)
            .recordKey(SOME_SOURCE_FETCH_FAILED.officialSource().id())
            .eventType("SourceFetchFailed")
            .partition(1)
            .offset(42L)
            .payload(SOME_SOURCE_FETCH_FAILED)
            .receivedAt(SOME_RECEIVED_AT)
            .build();
}
