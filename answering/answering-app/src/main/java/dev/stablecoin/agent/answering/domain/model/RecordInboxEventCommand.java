package dev.stablecoin.agent.answering.domain.model;

import dev.stablecoin.agent.ingester.api.event.IngesterEvent;
import lombok.Builder;
import java.util.UUID;

/**
 * An ingester event as consumed from Kafka, to be recorded in the inbox. It carries everything in an
 * {@link InboxEvent} except the received-at time, which the handler stamps.
 *
 * @param eventId the record's {@code X-Event-Id}
 * @param topic the topic it was read from
 * @param recordKey the record key
 * @param partition the Kafka partition it was read from
 * @param offset its offset in that partition
 * @param payload the event
 */
@Builder(toBuilder = true)
public record RecordInboxEventCommand(
        UUID eventId, String topic, String recordKey, int partition, long offset, IngesterEvent payload) {}
