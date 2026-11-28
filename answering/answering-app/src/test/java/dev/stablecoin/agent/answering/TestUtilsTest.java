package dev.stablecoin.agent.answering;

import static dev.stablecoin.agent.answering.TestUtils.eqIgnoring;
import static dev.stablecoin.agent.answering.TestUtils.eqIgnoringTimestamps;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class TestUtilsTest {

    private static final SampleEvent SOME_EVENT = new SampleEvent(
            UUID.fromString("00000000-0000-0000-0000-000000000001"),
            "MiCA Article 36",
            Instant.parse("2026-11-28T10:00:00Z"),
            LocalDate.parse("2026-11-28"),
            LocalDateTime.parse("2026-11-28T10:00:00"),
            ZonedDateTime.of(2026, 11, 28, 10, 0, 0, 0, ZoneOffset.UTC));

    private static final SampleEvent SOME_EVENT_AT_OTHER_TIMES = new SampleEvent(
            SOME_EVENT.eventId(),
            SOME_EVENT.name(),
            Instant.parse("2027-01-01T00:00:00Z"),
            LocalDate.parse("2027-01-01"),
            LocalDateTime.parse("2027-01-01T00:00:00"),
            ZonedDateTime.of(2027, 1, 1, 0, 0, 0, 0, ZoneOffset.UTC));

    private final Recorder recorder = mock(Recorder.class);

    @Test
    void shouldMatchWhenOnlyTimestampsDiffer() {
        // given
        given(recorder.record(eqIgnoringTimestamps(SOME_EVENT))).willReturn("matched");

        // when
        var result = recorder.record(SOME_EVENT_AT_OTHER_TIMES);

        // then
        assertThat(result).isEqualTo("matched");
    }

    @Test
    void shouldMatchWhenOnlyNamedFieldAndTimestampsDiffer() {
        // given
        given(recorder.record(eqIgnoring(SOME_EVENT, "eventId"))).willReturn("matched");
        var actual = withEventId(SOME_EVENT_AT_OTHER_TIMES, UUID.fromString("00000000-0000-0000-0000-000000000002"));

        // when
        var result = recorder.record(actual);

        // then
        assertThat(result).isEqualTo("matched");
    }

    @Test
    void shouldNotMatchIgnoringTimestampsWhenAnotherFieldDiffers() {
        // given
        given(recorder.record(eqIgnoringTimestamps(SOME_EVENT))).willReturn("matched");
        var actual = withEventId(SOME_EVENT, UUID.fromString("00000000-0000-0000-0000-000000000002"));

        // when
        var result = recorder.record(actual);

        // then
        assertThat(result).isNull();
    }

    @Test
    void shouldNotMatchIgnoringNamedFieldWhenAnotherFieldDiffers() {
        // given
        given(recorder.record(eqIgnoring(SOME_EVENT, "eventId"))).willReturn("matched");
        var actual = withName(SOME_EVENT, "MiCA Article 45");

        // when
        var result = recorder.record(actual);

        // then
        assertThat(result).isNull();
    }

    private static SampleEvent withEventId(SampleEvent event, UUID eventId) {
        return new SampleEvent(
                eventId,
                event.name(),
                event.instant(),
                event.localDate(),
                event.localDateTime(),
                event.zonedDateTime());
    }

    private static SampleEvent withName(SampleEvent event, String name) {
        return new SampleEvent(
                event.eventId(),
                name,
                event.instant(),
                event.localDate(),
                event.localDateTime(),
                event.zonedDateTime());
    }

    private record SampleEvent(
            UUID eventId,
            String name,
            Instant instant,
            LocalDate localDate,
            LocalDateTime localDateTime,
            ZonedDateTime zonedDateTime) {}

    interface Recorder {
        String record(SampleEvent event);
    }
}
