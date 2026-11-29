package dev.stablecoin.agent.ingester.infrastructure.messaging;

import static dev.stablecoin.agent.ingester.api.event.IngesterEventFixtures.SOME_SOURCE_FETCH_FAILED;
import static dev.stablecoin.agent.ingester.infrastructure.messaging.OutboxEventPublisher.EVENT_ID_CONTEXT_KEY;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.times;

import io.namastack.outbox.Outbox;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class OutboxEventPublisherTest {

    @Mock
    private Outbox outbox;

    @InjectMocks
    private OutboxEventPublisher publisher;

    @Captor
    private ArgumentCaptor<Object> payload;

    @Captor
    private ArgumentCaptor<String> key;

    @Captor
    private ArgumentCaptor<Map<String, String>> context;

    @Test
    void shouldScheduleSourceEventKeyedByOfficialSourceWithEventId() {
        // given
        var event = SOME_SOURCE_FETCH_FAILED;

        // when
        publisher.publish(event);

        // then
        then(outbox).should().schedule(payload.capture(), key.capture(), context.capture());
        var actual = new Scheduled(payload.getValue(), key.getValue(), context.getValue());
        var eventId = UUID.fromString(actual.context().get(EVENT_ID_CONTEXT_KEY));
        var expected =
                new Scheduled(event, event.officialSource().id(), Map.of(EVENT_ID_CONTEXT_KEY, eventId.toString()));
        assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    }

    @Test
    void shouldGiveEachPublishItsOwnEventId() {
        // given
        var event = SOME_SOURCE_FETCH_FAILED;

        // when
        publisher.publish(event);
        publisher.publish(event);

        // then
        then(outbox).should(times(2)).schedule(payload.capture(), key.capture(), context.capture());
        var eventIds = context.getAllValues().stream()
                .map(scheduled -> scheduled.get(EVENT_ID_CONTEXT_KEY))
                .toList();
        assertThat(eventIds).hasSize(2).doesNotHaveDuplicates();
    }

    @Test
    void shouldRejectNullEvent() {
        // when/then
        assertThatThrownBy(() -> publisher.publish(null))
                .isInstanceOf(NullPointerException.class)
                .hasMessage("Cannot publish a null ingester event");
        then(outbox).shouldHaveNoInteractions();
    }

    private record Scheduled(Object payload, String key, Map<String, String> context) {}
}
