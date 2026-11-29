package dev.stablecoin.agent.answering.api.model.common;

import lombok.Builder;
import java.util.List;
import java.util.Map;

/**
 * The body of every error response Answering's endpoints return (coding-standards §7.4).
 *
 * @param code the structured error code, {@code SCA-ANS-NNNN}
 * @param status the HTTP status reason phrase
 * @param message a human-readable message, the reason phrase only for a 5XX
 * @param details field-level errors, or null when there are none
 */
@Builder
public record ApiError(String code, String status, String message, Detail details) {

    /**
     * @param documentLink a link to documentation about the error, or null
     * @param errors each invalid field path or request parameter name with its messages
     */
    @Builder
    public record Detail(String documentLink, Map<String, List<String>> errors) {}
}
