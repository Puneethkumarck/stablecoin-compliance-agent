package dev.stablecoin.agent.answering.application.stream;

import static dev.stablecoin.agent.answering.domain.model.InboxEventFixtures.SOME_EVENT_ID;
import static dev.stablecoin.agent.answering.domain.model.InboxEventFixtures.SOME_RECORD_INBOX_EVENT_COMMAND;
import static java.nio.charset.StandardCharsets.UTF_8;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.then;

import dev.stablecoin.agent.answering.domain.handler.RecordInboxEventHandler;
import dev.stablecoin.agent.ingester.api.event.EventHeaders;
import dev.stablecoin.agent.ingester.api.event.IngesterEvent;
import java.util.Optional;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.common.header.internals.RecordHeaders;
import org.apache.kafka.common.record.TimestampType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.kafka.support.serializer.DeserializationException;

@ExtendWith(MockitoExtension.class)
class SourceFetchFailedListenerTest {

    @Mock
    private RecordInboxEventHandler recordInboxEventHandler;

    private SourceFetchFailedListener listener;

    @BeforeEach
    void setUp() {
        listener = new SourceFetchFailedListener(recordInboxEventHandler);
    }

    @Test
    void shouldRecordEvent() {
        // given
        var record = record(SOME_RECORD_INBOX_EVENT_COMMAND.payload());

        // when
        listener.onEvent(record);

        // then
        then(recordInboxEventHandler).should().handle(SOME_RECORD_INBOX_EVENT_COMMAND);
    }

    @Test
    void shouldRejectNullValueAsDeserializationFailure() {
        // given
        var record = record(null);

        // when / then
        assertThatThrownBy(() -> listener.onEvent(record)).isInstanceOf(DeserializationException.class);
        then(recordInboxEventHandler).shouldHaveNoInteractions();
    }

    // The value deserializer already turns this away; the listener's own check is the defence if it ever doesn't.
    @Test
    void shouldRejectBadEventIdAsDeserializationFailure() {
        // given
        var record = record(SOME_RECORD_INBOX_EVENT_COMMAND.payload(), "not-a-uuid");

        // when / then
        assertThatThrownBy(() -> listener.onEvent(record)).isInstanceOf(DeserializationException.class);
        then(recordInboxEventHandler).shouldHaveNoInteractions();
    }

    private static ConsumerRecord<String, IngesterEvent> record(IngesterEvent value) {
        return record(value, SOME_EVENT_ID.toString());
    }

    private static ConsumerRecord<String, IngesterEvent> record(IngesterEvent value, String eventId) {
        var command = SOME_RECORD_INBOX_EVENT_COMMAND;
        var headers = new RecordHeaders();
        headers.add(EventHeaders.EVENT_ID, eventId.getBytes(UTF_8));
        return new ConsumerRecord<>(
                command.topic(),
                command.partition(),
                command.offset(),
                0L,
                TimestampType.CREATE_TIME,
                -1,
                -1,
                command.recordKey(),
                value,
                headers,
                Optional.empty());
    }
}
