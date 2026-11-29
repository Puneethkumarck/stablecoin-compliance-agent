package dev.stablecoin.agent.answering.domain.port;

import dev.stablecoin.agent.answering.domain.model.InboxEvent;

/** The inbox of ingester events, one entry per event id (system design §3.1). */
public interface InboxRepository {

    /**
     * Records the event unless its event id is already recorded, in which case nothing changes. Runs in the caller's
     * transaction.
     *
     * @return {@code true} if the event was recorded, {@code false} if its event id was already present
     */
    boolean recordIfAbsent(InboxEvent event);
}
