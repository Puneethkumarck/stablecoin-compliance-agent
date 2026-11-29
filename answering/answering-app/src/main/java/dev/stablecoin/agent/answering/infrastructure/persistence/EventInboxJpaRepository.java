package dev.stablecoin.agent.answering.infrastructure.persistence;

import java.time.Instant;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Spring Data access to {@code event_inbox}. */
interface EventInboxJpaRepository extends JpaRepository<EventInboxEntity, UUID> {

    /**
     * Inserts the row unless its event id is already present, in one statement, so two deliveries of one event can
     * never both insert (design D5). {@code save()} would select first and then insert.
     *
     * @return the number of rows inserted: 1, or 0 for a known event id
     */
    @Modifying
    @Query(nativeQuery = true, value = """
                    INSERT INTO event_inbox
                        (event_id, topic, record_key, event_type, kafka_partition, kafka_offset, payload, received_at)
                    VALUES
                        (:eventId, :topic, :recordKey, :eventType, :partition, :offset, CAST(:payload AS jsonb),
                         :receivedAt)
                    ON CONFLICT (event_id) DO NOTHING
                    """)
    int insertIfAbsent(
            @Param("eventId") UUID eventId,
            @Param("topic") String topic,
            @Param("recordKey") String recordKey,
            @Param("eventType") String eventType,
            @Param("partition") int partition,
            @Param("offset") long offset,
            @Param("payload") String payload,
            @Param("receivedAt") Instant receivedAt);
}
