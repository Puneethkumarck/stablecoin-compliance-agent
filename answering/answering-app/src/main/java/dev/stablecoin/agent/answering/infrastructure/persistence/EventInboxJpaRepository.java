package dev.stablecoin.agent.answering.infrastructure.persistence;

import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

/** Spring Data access to {@code event_inbox}; its insert that skips a known event id arrives with the adapter. */
interface EventInboxJpaRepository extends JpaRepository<EventInboxEntity, UUID> {}
