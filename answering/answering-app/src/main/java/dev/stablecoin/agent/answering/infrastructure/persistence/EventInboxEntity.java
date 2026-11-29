package dev.stablecoin.agent.answering.infrastructure.persistence;

import static org.hibernate.type.SqlTypes.JSON;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.ToString;
import java.time.Instant;
import java.util.UUID;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;

/**
 * One row of {@code event_inbox} (V2__7). Rows are written only by {@link EventInboxJpaRepository}'s insert that
 * skips a known event id (design D5); the entity exists so that schema validation checks the table, and so that
 * E2's loader can read rows through JPA.
 */
@Entity
@Table(name = "event_inbox")
@NoArgsConstructor
@AllArgsConstructor
@Builder(toBuilder = true)
@Getter
@Setter
@ToString(onlyExplicitlyIncluded = true)
class EventInboxEntity {

    @Id
    @ToString.Include
    @Column(name = "event_id", nullable = false, updatable = false)
    private UUID eventId;

    @Column(name = "topic", nullable = false, updatable = false)
    private String topic;

    @Column(name = "record_key", nullable = false, updatable = false)
    private String recordKey;

    @Column(name = "event_type", nullable = false, updatable = false)
    private String eventType;

    @Column(name = "kafka_partition", nullable = false, updatable = false)
    private int partition;

    @Column(name = "kafka_offset", nullable = false, updatable = false)
    private long offset;

    @JdbcTypeCode(JSON)
    @Column(name = "payload", columnDefinition = "jsonb", nullable = false, updatable = false)
    private String payload;

    @Column(name = "received_at", nullable = false, updatable = false)
    private Instant receivedAt;
}
