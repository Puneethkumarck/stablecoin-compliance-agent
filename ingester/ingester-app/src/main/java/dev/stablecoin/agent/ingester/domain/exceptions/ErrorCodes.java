package dev.stablecoin.agent.ingester.domain.exceptions;

import static lombok.AccessLevel.PRIVATE;

import lombok.NoArgsConstructor;

/**
 * The ingester's error codes, {@code SCA-ING-NNNN}. The ingester serves no API (ADR 0019), so its codes name failures
 * in its logs and failure events; its domain exceptions carry no code (coding-standards §2.6).
 *
 * <p>Codes 0001-0049 are for failures caused by input, such as an Official source refusing a request, and 0050 onwards
 * for the ingester's own failures. Each code is added with the first failure that uses it.
 */
@NoArgsConstructor(access = PRIVATE)
public final class ErrorCodes {

    static String code(int number) {
        if (number < 1 || number > 9999) {
            throw new IllegalArgumentException("Error code number must be between 1 and 9999: " + number);
        }
        return "SCA-ING-%04d".formatted(number);
    }
}
