package dev.stablecoin.agent.answering;

import dev.stablecoin.agent.ingester.api.event.SourceFetchFailed;
import tools.jackson.databind.json.JsonMapper;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Reads {@code event_inbox} rows for the tests. The payload is read back into the event, because {@code jsonb}
 * reorders keys and whitespace, so its text never equals the bytes that were sent (design D8).
 */
public final class InboxRows {

    private final JdbcTemplate jdbcTemplate;
    private final JsonMapper jsonMapper;

    public InboxRows(JdbcTemplate jdbcTemplate, JsonMapper jsonMapper) {
        this.jdbcTemplate = jdbcTemplate;
        this.jsonMapper = jsonMapper;
    }

    /** Every row for that event id; the inbox allows at most one. */
    public List<InboxRow> byEventId(UUID eventId) {
        return jdbcTemplate.query(
                """
                SELECT event_id, topic, record_key, event_type, kafka_partition, kafka_offset, payload::text AS payload,
                       received_at
                FROM event_inbox WHERE event_id = ?
                """,
                (row, rowNumber) -> new InboxRow(
                        row.getObject("event_id", UUID.class),
                        row.getString("topic"),
                        row.getString("record_key"),
                        row.getString("event_type"),
                        row.getInt("kafka_partition"),
                        row.getLong("kafka_offset"),
                        jsonMapper.readValue(row.getString("payload"), SourceFetchFailed.class),
                        row.getTimestamp("received_at").toInstant()),
                eventId);
    }

    /** One {@code event_inbox} row, with its payload read back as the event. */
    public record InboxRow(
            UUID eventId,
            String topic,
            String recordKey,
            String eventType,
            int partition,
            long offset,
            SourceFetchFailed payload,
            Instant receivedAt) {}
}
