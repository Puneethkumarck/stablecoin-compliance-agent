package dev.stablecoin.agent.ingester.api.event;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import org.junit.jupiter.api.Test;

class WireFormatFixturesTest {

    @Test
    void shouldLoadSourceFetchFailedRecordWithEveryHeaderAndUntrimmedValue() {
        // given
        var expected = new WireRecord(
                "source.fetch-failed",
                "eu-cellar",
                Map.of(
                        "X-Event-Id", "0b9e7f3c-5d1a-4c8e-9f2b-6a4d3e1c7b05".getBytes(UTF_8),
                        "__TypeId__", "dev.stablecoin.agent.ingester.api.event.SourceFetchFailed".getBytes(UTF_8)),
                ("{\"officialSource\":{\"id\":\"eu-cellar\"},\"failedAt\":\"2026-11-20T09:30:00Z\","
                                + "\"reason\":\"Connection timed out after 30 s\"}")
                        .getBytes(UTF_8));

        // when
        var actual = WireFormatFixtures.sourceFetchFailed();

        // then
        assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    }
}
