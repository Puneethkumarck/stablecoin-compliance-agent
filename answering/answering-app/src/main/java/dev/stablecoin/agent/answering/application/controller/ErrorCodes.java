package dev.stablecoin.agent.answering.application.controller;

import static lombok.AccessLevel.PRIVATE;

import lombok.NoArgsConstructor;

/** Answering's error codes, {@code SCA-ANS-NNNN}, returned in {@code ApiError.code} (coding-standards §2.6). */
@NoArgsConstructor(access = PRIVATE)
public final class ErrorCodes {

    // Client errors (4XX): codes 0001-0049.
    // Reserved, added with the epic that raises them: 0003 forbidden (E5), 0006 idempotency, 0007 conflict.
    public static final String BAD_REQUEST_CODE = code(1);
    public static final String NOT_FOUND_CODE = code(2);

    // Server errors (5XX): codes 0050 onwards.
    // Reserved, added with the epic that raises it: 0051 external service.
    public static final String INTERNAL_ERROR_CODE = code(50);

    static String code(int number) {
        if (number < 1 || number > 9999) {
            throw new IllegalArgumentException("Error code number must be between 1 and 9999: " + number);
        }
        return "SCA-ANS-%04d".formatted(number);
    }
}
