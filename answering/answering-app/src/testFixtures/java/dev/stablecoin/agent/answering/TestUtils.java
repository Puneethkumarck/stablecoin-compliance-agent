package dev.stablecoin.agent.answering;

import static lombok.AccessLevel.PRIVATE;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.argThat;

import lombok.NoArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZonedDateTime;

/** Argument matchers that compare recursively and ignore timestamps (testing-standards §11). */
@Slf4j
@NoArgsConstructor(access = PRIVATE)
public final class TestUtils {

    public static <T> T eqIgnoringTimestamps(T expected) {
        return eqIgnoring(expected);
    }

    public static <T> T eqIgnoring(T expected, String... fieldsToIgnore) {
        return argThat(actual -> isEqualIgnoringTimestampsAnd(actual, expected, fieldsToIgnore));
    }

    private static <T> boolean isEqualIgnoringTimestampsAnd(T actual, T expected, String... fieldsToIgnore) {
        try {
            assertThat(actual)
                    .usingRecursiveComparison()
                    .ignoringFieldsOfTypes(ZonedDateTime.class, LocalDateTime.class, LocalDate.class, Instant.class)
                    .ignoringFields(fieldsToIgnore)
                    .isEqualTo(expected);
            return true;
        } catch (AssertionError mismatch) {
            log.error("Comparison failed: {}", mismatch.toString());
            return false;
        }
    }
}
