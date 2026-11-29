package dev.stablecoin.agent.ingester.infrastructure.messaging;

import static org.springframework.transaction.annotation.Propagation.MANDATORY;

import dev.stablecoin.agent.ingester.api.event.IngesterEvent;
import dev.stablecoin.agent.ingester.api.event.SourceFetchFailed;
import dev.stablecoin.agent.ingester.domain.port.EventPublisher;
import io.namastack.outbox.Outbox;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Stores each event on the outbox in the caller's transaction (ADR 0022, design D6). {@code MANDATORY} propagation
 * makes a publish outside a transaction fail, so an event can never be sent for a change that did not commit.
 */
@Slf4j
@Component
@RequiredArgsConstructor
class OutboxEventPublisher implements EventPublisher {

    /** The outbox context key that carries the event id to {@link KafkaOutboxHandler}. Internal to the ingester. */
    static final String EVENT_ID_CONTEXT_KEY = "eventId";

    private final Outbox outbox;

    @Override
    @Transactional(propagation = MANDATORY)
    public void publish(IngesterEvent event) {
        Objects.requireNonNull(event, "Cannot publish a null ingester event");
        var key = keyOf(event);
        var eventId = UUID.randomUUID().toString();
        outbox.schedule(event, key, Map.of(EVENT_ID_CONTEXT_KEY, eventId));
        log.debug(
                "Scheduled ingester event type={} key={} eventId={}",
                event.getClass().getSimpleName(),
                key,
                eventId);
    }

    /**
     * Source events are keyed by Official source, Instrument events by Official identifier and rebuild events by
     * rebuild id (system design §3.2). Each case arrives with its event.
     */
    private static String keyOf(IngesterEvent event) {
        return switch (event) {
            case SourceFetchFailed sourceEvent -> sourceEvent.officialSource().id();
        };
    }
}
