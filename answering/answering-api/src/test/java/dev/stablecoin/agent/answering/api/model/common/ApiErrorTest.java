package dev.stablecoin.agent.answering.api.model.common;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class ApiErrorTest {

    @Test
    void shouldBuildErrorWithEveryField() {
        // given
        var expected = new ApiError(
                "SCA-ANS-0001",
                "Bad Request",
                "Invalid request content",
                new ApiError.Detail("https://docs.example/errors", Map.of("name", List.of("must not be blank"))));

        // when
        var actual = ApiError.builder()
                .code("SCA-ANS-0001")
                .status("Bad Request")
                .message("Invalid request content")
                .details(ApiError.Detail.builder()
                        .documentLink("https://docs.example/errors")
                        .errors(Map.of("name", List.of("must not be blank")))
                        .build())
                .build();

        // then
        assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    }
}
