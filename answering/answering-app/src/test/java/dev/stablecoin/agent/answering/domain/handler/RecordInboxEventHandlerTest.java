package dev.stablecoin.agent.answering.domain.handler;

import static dev.stablecoin.agent.answering.domain.model.InboxEventFixtures.SOME_INBOX_EVENT;
import static dev.stablecoin.agent.answering.domain.model.InboxEventFixtures.SOME_RECEIVED_AT;
import static dev.stablecoin.agent.answering.domain.model.InboxEventFixtures.SOME_RECORD_INBOX_EVENT_COMMAND;
import static java.time.ZoneOffset.UTC;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;

import dev.stablecoin.agent.answering.domain.port.InboxRepository;
import java.time.Clock;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class RecordInboxEventHandlerTest {

    @Mock
    private InboxRepository inboxRepository;

    private RecordInboxEventHandler handler;

    @BeforeEach
    void setUp() {
        handler = new RecordInboxEventHandler(inboxRepository, Clock.fixed(SOME_RECEIVED_AT, UTC));
    }

    @Test
    void shouldRecordEventStampedWithReceivedAt() {
        // given
        given(inboxRepository.recordIfAbsent(SOME_INBOX_EVENT)).willReturn(true);

        // when
        var recorded = handler.handle(SOME_RECORD_INBOX_EVENT_COMMAND);

        // then
        assertThat(recorded).isTrue();
        then(inboxRepository).should().recordIfAbsent(SOME_INBOX_EVENT);
    }

    @Test
    void shouldReportSkippedDuplicate() {
        // given
        given(inboxRepository.recordIfAbsent(SOME_INBOX_EVENT)).willReturn(false);

        // when
        var recorded = handler.handle(SOME_RECORD_INBOX_EVENT_COMMAND);

        // then
        assertThat(recorded).isFalse();
    }
}
