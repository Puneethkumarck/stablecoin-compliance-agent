package dev.stablecoin.agent.ingester.api.event;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class EventHeadersTest {

    @Test
    void shouldNameEventIdHeader() {
        // when/then
        assertThat(EventHeaders.EVENT_ID).isEqualTo("X-Event-Id");
    }
}
