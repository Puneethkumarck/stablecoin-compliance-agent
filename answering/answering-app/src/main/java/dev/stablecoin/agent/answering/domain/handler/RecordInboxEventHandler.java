package dev.stablecoin.agent.answering.domain.handler;

import dev.stablecoin.agent.answering.domain.model.InboxEvent;
import dev.stablecoin.agent.answering.domain.model.RecordInboxEventCommand;
import dev.stablecoin.agent.answering.domain.port.InboxRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import java.time.Clock;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Records a consumed ingester event in the inbox, once per event id (system design §3.1). This is all the listener
 * does with an event: loading is driven later from the inbox, by Answering's database.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class RecordInboxEventHandler {

    private final InboxRepository inboxRepository;
    private final Clock clock;

    /**
     * Stamps the time received and records the event, skipping an event id that is already recorded.
     *
     * @return {@code true} if the event was recorded, {@code false} if it was a redelivery and was skipped
     */
    @Transactional
    public boolean handle(RecordInboxEventCommand command) {
        var event = InboxEvent.builder()
                .eventId(command.eventId())
                .topic(command.topic())
                .recordKey(command.recordKey())
                .eventType(command.payload().getClass().getSimpleName())
                .partition(command.partition())
                .offset(command.offset())
                .payload(command.payload())
                .receivedAt(clock.instant())
                .build();
        var recorded = inboxRepository.recordIfAbsent(event);
        if (!recorded) {
            log.debug("Skipped redelivered event {} from {}", command.eventId(), command.topic());
        }
        return recorded;
    }
}
