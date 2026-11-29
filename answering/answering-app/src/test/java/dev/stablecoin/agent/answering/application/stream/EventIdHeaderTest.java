package dev.stablecoin.agent.answering.application.stream;

import static dev.stablecoin.agent.answering.domain.model.InboxEventFixtures.SOME_EVENT_ID;
import static java.nio.charset.StandardCharsets.UTF_8;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.stablecoin.agent.ingester.api.event.EventHeaders;
import org.apache.kafka.common.errors.SerializationException;
import org.apache.kafka.common.header.internals.RecordHeaders;
import org.junit.jupiter.api.Test;

class EventIdHeaderTest {

    @Test
    void shouldReadUuidFromHeader() {
        // given
        var headers = new RecordHeaders();
        headers.add(EventHeaders.EVENT_ID, SOME_EVENT_ID.toString().getBytes(UTF_8));

        // when
        var eventId = EventIdHeader.from(headers);

        // then
        assertThat(eventId).isEqualTo(SOME_EVENT_ID);
    }

    @Test
    void shouldRejectMissingHeader() {
        // given
        var headers = new RecordHeaders();

        // when / then
        assertThatThrownBy(() -> EventIdHeader.from(headers))
                .isInstanceOf(SerializationException.class)
                .hasMessage("Record has no X-Event-Id header");
    }

    @Test
    void shouldRejectHeaderThatIsNotUuid() {
        // given
        var headers = new RecordHeaders();
        headers.add(EventHeaders.EVENT_ID, "not-a-uuid".getBytes(UTF_8));

        // when / then
        assertThatThrownBy(() -> EventIdHeader.from(headers))
                .isInstanceOf(SerializationException.class)
                .hasMessage("Record has an X-Event-Id header that is not a UUID: not-a-uuid");
    }
}
