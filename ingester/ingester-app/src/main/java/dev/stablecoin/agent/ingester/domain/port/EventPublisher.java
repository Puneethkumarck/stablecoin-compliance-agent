package dev.stablecoin.agent.ingester.domain.port;

import dev.stablecoin.agent.ingester.api.event.IngesterEvent;

/**
 * Publishes an ingester event (ADR 0022, system design §3.1). The event is stored with the caller's transaction and
 * sent to Kafka only after it commits, so a caller must already be in a transaction: publishing outside one fails.
 */
public interface EventPublisher {

    void publish(IngesterEvent event);
}
