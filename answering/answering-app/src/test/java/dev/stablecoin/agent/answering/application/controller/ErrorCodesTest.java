package dev.stablecoin.agent.answering.application.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class ErrorCodesTest {

    @Test
    void shouldZeroPadCodeNumber() {
        // when
        var code = ErrorCodes.code(2);

        // then
        assertThat(code).isEqualTo("SCA-ANS-0002");
    }

    @ParameterizedTest
    @ValueSource(ints = {0, -1, 10000})
    void shouldRejectCodeNumberOutsideRange(int number) {
        // when / then
        assertThatThrownBy(() -> ErrorCodes.code(number))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Error code number must be between 1 and 9999: " + number);
    }
}
