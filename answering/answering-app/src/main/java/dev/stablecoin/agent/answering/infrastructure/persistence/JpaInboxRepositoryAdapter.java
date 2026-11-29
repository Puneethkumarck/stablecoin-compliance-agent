package dev.stablecoin.agent.answering.infrastructure.persistence;

import dev.stablecoin.agent.answering.domain.model.InboxEvent;
import dev.stablecoin.agent.answering.domain.port.InboxRepository;
import lombok.RequiredArgsConstructor;
import tools.jackson.databind.json.JsonMapper;
import org.springframework.stereotype.Component;

/**
 * The inbox in {@code event_inbox}. The payload is stored as the contract's JSON, written with Boot's
 * {@link JsonMapper}, the same configuration the ingester sends with (design D5). It runs in the caller's
 * transaction.
 */
@Component
@RequiredArgsConstructor
class JpaInboxRepositoryAdapter implements InboxRepository {

    private final EventInboxJpaRepository repository;
    private final JsonMapper jsonMapper;

    @Override
    public boolean recordIfAbsent(InboxEvent event) {
        var inserted = repository.insertIfAbsent(
                event.eventId(),
                event.topic(),
                event.recordKey(),
                event.eventType(),
                event.partition(),
                event.offset(),
                jsonMapper.writeValueAsString(event.payload()),
                event.receivedAt());
        return inserted == 1;
    }
}
