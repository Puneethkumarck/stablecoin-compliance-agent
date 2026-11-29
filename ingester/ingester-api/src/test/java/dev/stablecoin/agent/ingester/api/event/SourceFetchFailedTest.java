package dev.stablecoin.agent.ingester.api.event;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import org.junit.jupiter.api.Test;

class SourceFetchFailedTest {

    @Test
    void shouldPublishToSourceFetchFailedTopic() {
        // when/then
        assertThat(SourceFetchFailed.TOPIC).isEqualTo("source.fetch-failed");
    }

    @Test
    void shouldBuildEveryField() {
        // given
        var expected = new SourceFetchFailed(
                new OfficialSource("eu-cellar"),
                Instant.parse("2026-11-20T09:30:00Z"),
                "Connection timed out after 30 s");

        // when
        var actual = SourceFetchFailed.builder()
                .officialSource(new OfficialSource("eu-cellar"))
                .failedAt(Instant.parse("2026-11-20T09:30:00Z"))
                .reason("Connection timed out after 30 s")
                .build();

        // then
        assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    }

    @Test
    void shouldBelongToIngesterEventFamily() {
        // when/then
        assertThat(IngesterEvent.class.isAssignableFrom(SourceFetchFailed.class))
                .isTrue();
    }
}
