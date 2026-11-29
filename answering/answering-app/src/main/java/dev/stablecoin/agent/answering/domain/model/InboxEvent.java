package dev.stablecoin.agent.answering.domain.model;

import dev.stablecoin.agent.ingester.api.event.IngesterEvent;
import lombok.Builder;
import java.time.Instant;
import java.util.UUID;

/**
 * An ingester event as recorded in the inbox (system design §3.1): one per event id, kept with where it was read from
 * Kafka so that E2's loader can process each Instrument's events in published order.
 *
 * @param eventId the record's {@code X-Event-Id}
 * @param topic the topic it was read from
 * @param recordKey the record key, for example the Official source of a source event
 * @param eventType the event record's simple name, for example {@code SourceFetchFailed}
 * @param partition the Kafka partition it was read from
 * @param offset its offset in that partition
 * @param payload the event
 * @param receivedAt when Answering recorded it
 */
@Builder(toBuilder = true)
public record InboxEvent(
        UUID eventId,
        String topic,
        String recordKey,
        String eventType,
        int partition,
        long offset,
        IngesterEvent payload,
        Instant receivedAt) {}
