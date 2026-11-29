package dev.stablecoin.agent.answering.application.config;

import static dev.stablecoin.agent.answering.domain.model.InboxEventFixtures.SOME_EVENT_ID;
import static dev.stablecoin.agent.ingester.api.event.IngesterEventFixtures.SOME_SOURCE_FETCH_FAILED;
import static java.nio.charset.StandardCharsets.UTF_8;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;

import dev.stablecoin.agent.ingester.api.event.EventHeaders;
import dev.stablecoin.agent.ingester.api.event.IngesterEvent;
import dev.stablecoin.agent.ingester.api.event.SourceFetchFailed;
import org.apache.kafka.common.errors.SerializationException;
import org.apache.kafka.common.header.internals.RecordHeaders;
import org.apache.kafka.common.serialization.Deserializer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class EventIdCheckingDeserializerTest {

    private static final byte[] SOME_VALUE = "{}".getBytes(UTF_8);

    @Mock
    private Deserializer<IngesterEvent> delegate;

    private EventIdCheckingDeserializer deserializer;

    @BeforeEach
    void setUp() {
        deserializer = new EventIdCheckingDeserializer(delegate);
    }

    @Test
    void shouldDelegateWhenEventIdIsValid() {
        // given
        var headers = headersWithEventId(SOME_EVENT_ID.toString());
        given(delegate.deserialize(SourceFetchFailed.TOPIC, headers, SOME_VALUE))
                .willReturn(SOME_SOURCE_FETCH_FAILED);

        // when
        var event = deserializer.deserialize(SourceFetchFailed.TOPIC, headers, SOME_VALUE);

        // then
        assertThat(event).isEqualTo(SOME_SOURCE_FETCH_FAILED);
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = "not-a-uuid")
    void shouldRejectBadEventIdWithoutCallingDelegate(String eventId) {
        // given
        var headers = eventId == null ? new RecordHeaders() : headersWithEventId(eventId);

        // when / then
        assertThatThrownBy(() -> deserializer.deserialize(SourceFetchFailed.TOPIC, headers, SOME_VALUE))
                .isInstanceOf(SerializationException.class);
        then(delegate).shouldHaveNoInteractions();
    }

    private static RecordHeaders headersWithEventId(String eventId) {
        var headers = new RecordHeaders();
        headers.add(EventHeaders.EVENT_ID, eventId.getBytes(UTF_8));
        return headers;
    }
}
