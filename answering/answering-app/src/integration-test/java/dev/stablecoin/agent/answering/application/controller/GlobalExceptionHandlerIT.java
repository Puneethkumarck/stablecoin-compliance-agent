package dev.stablecoin.agent.answering.application.controller;

import static dev.stablecoin.agent.answering.application.controller.ErrorCodes.BAD_REQUEST_CODE;
import static dev.stablecoin.agent.answering.application.controller.ErrorCodes.INTERNAL_ERROR_CODE;
import static dev.stablecoin.agent.answering.application.controller.ErrorCodes.NOT_FOUND_CODE;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.HttpStatus.BAD_REQUEST;
import static org.springframework.http.HttpStatus.INTERNAL_SERVER_ERROR;
import static org.springframework.http.HttpStatus.NOT_FOUND;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.http.MediaType.TEXT_PLAIN;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import dev.stablecoin.agent.answering.RestControllerAbstractTest;
import java.util.List;
import java.util.Map;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Answering's error format, through a test-only controller that fails in every way the handler maps. The controller is
 * nested, so only this test's context has it (design D11).
 */
@Import(GlobalExceptionHandlerIT.ErrorProbeController.class)
class GlobalExceptionHandlerIT extends RestControllerAbstractTest {

    private static final String INVALID_REQUEST_CONTENT = "Invalid request content";
    private static final String BLANK_BODY = "{\"name\":\" \"}";

    @Test
    void shouldReturnSanitizedInternalErrorForUnmappedDomainException() throws Exception {
        // when
        var result = mockMvc.perform(get("/probe/domain-exception")).andReturn();

        // then
        assertApiError(result, INTERNAL_SERVER_ERROR, INTERNAL_ERROR_CODE, "Internal Server Error");
        assertThat(result.getResponse().getContentAsString()).doesNotContain("secret detail");
    }

    @Test
    void shouldReturnBadRequestWithFieldErrorsForInvalidBody() throws Exception {
        // when
        var result = mockMvc.perform(
                        post("/probe/body").contentType(APPLICATION_JSON).content(BLANK_BODY))
                .andReturn();

        // then
        assertApiError(
                result,
                BAD_REQUEST,
                BAD_REQUEST_CODE,
                INVALID_REQUEST_CONTENT,
                Map.of("name", List.of("must not be blank")));
    }

    @Test
    void shouldReturnBadRequestWithPathVariableNameForInvalidPathVariable() throws Exception {
        // when
        var result = mockMvc.perform(get("/probe/path/ab")).andReturn();

        // then
        assertApiError(
                result,
                BAD_REQUEST,
                BAD_REQUEST_CODE,
                INVALID_REQUEST_CONTENT,
                Map.of("code", List.of("size must be between 3 and 2147483647")));
    }

    @Test
    void shouldReturnBadRequestWithQueryParameterNameForInvalidQueryParameter() throws Exception {
        // when
        var result = mockMvc.perform(get("/probe/query").param("q", "0")).andReturn();

        // then
        assertApiError(
                result,
                BAD_REQUEST,
                BAD_REQUEST_CODE,
                INVALID_REQUEST_CONTENT,
                Map.of("q", List.of("must be greater than or equal to 1")));
    }

    @Test
    void shouldReturnBadRequestWithHeaderNameForInvalidHeader() throws Exception {
        // when
        var result = mockMvc.perform(get("/probe/header").header("X-Probe", "too-long"))
                .andReturn();

        // then
        assertApiError(
                result,
                BAD_REQUEST,
                BAD_REQUEST_CODE,
                INVALID_REQUEST_CONTENT,
                Map.of("X-Probe", List.of("size must be between 0 and 5")));
    }

    @Test
    void shouldReturnBadRequestWithBodyAndParameterErrorsTogether() throws Exception {
        // when
        var result = mockMvc.perform(post("/probe/body-and-query")
                        .param("q", "0")
                        .contentType(APPLICATION_JSON)
                        .content(BLANK_BODY))
                .andReturn();

        // then
        assertApiError(
                result,
                BAD_REQUEST,
                BAD_REQUEST_CODE,
                INVALID_REQUEST_CONTENT,
                Map.of(
                        "name", List.of("must not be blank"),
                        "q", List.of("must be greater than or equal to 1")));
    }

    @Test
    void shouldReturnInternalErrorForInvalidReturnValue() throws Exception {
        // when
        var result = mockMvc.perform(get("/probe/null-return")).andReturn();

        // then
        assertApiError(result, INTERNAL_SERVER_ERROR, INTERNAL_ERROR_CODE, "Internal Server Error");
    }

    @Test
    void shouldReturnBadRequestForMalformedJson() throws Exception {
        // when
        var result = mockMvc.perform(
                        post("/probe/typed-body").contentType(APPLICATION_JSON).content("{\"name\":"))
                .andReturn();

        // then
        assertApiError(result, BAD_REQUEST, BAD_REQUEST_CODE, "Bad Request");
    }

    @Test
    void shouldReturnNotFoundForUnknownPath() throws Exception {
        // when
        var result = mockMvc.perform(get("/probe/does-not-exist")).andReturn();

        // then
        assertApiError(result, NOT_FOUND, NOT_FOUND_CODE, "Not Found");
    }

    @Test
    void shouldReturnNotAcceptableWithEmptyBodyWhenClientAcceptsNoJson() throws Exception {
        // given
        var expected = new RawResponse(406, "");

        // when
        var result = mockMvc.perform(get("/probe/json").accept(TEXT_PLAIN)).andReturn();

        // then
        var actual = new RawResponse(
                result.getResponse().getStatus(), result.getResponse().getContentAsString());
        assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    }

    @Test
    void shouldReturnSanitizedInternalErrorForWebLayerServerError() throws Exception {
        // when
        var result = mockMvc.perform(get("/probe/missing-path-variable")).andReturn();

        // then
        assertApiError(result, INTERNAL_SERVER_ERROR, INTERNAL_ERROR_CODE, "Internal Server Error");
    }

    private record RawResponse(int status, String body) {}

    record ProbeBody(@NotBlank String name) {}

    static class ProbeDomainException extends RuntimeException {
        ProbeDomainException(String message) {
            super(message);
        }
    }

    @RestController
    @RequestMapping("/probe")
    static class ErrorProbeController {

        @GetMapping("/domain-exception")
        ProbeBody domainException() {
            throw new ProbeDomainException("secret detail");
        }

        @PostMapping("/body")
        ProbeBody body(@Valid @RequestBody ProbeBody body) {
            return body;
        }

        @GetMapping("/path/{code}")
        String path(@PathVariable @Size(min = 3) String code) {
            return code;
        }

        @GetMapping("/query")
        int query(@RequestParam("q") @Min(1) int limit) {
            return limit;
        }

        @GetMapping("/header")
        String header(@RequestHeader("X-Probe") @Size(max = 5) String probe) {
            return probe;
        }

        @PostMapping("/body-and-query")
        ProbeBody bodyAndQuery(@Valid @RequestBody ProbeBody body, @RequestParam("q") @Min(1) int limit) {
            return body;
        }

        @GetMapping("/null-return")
        @NotNull ProbeBody nullReturn() {
            return null;
        }

        @PostMapping("/typed-body")
        ProbeBody typedBody(@RequestBody ProbeBody body) {
            return body;
        }

        @GetMapping(path = "/json", produces = "application/json")
        ProbeBody json() {
            return new ProbeBody("probe");
        }

        @GetMapping("/missing-path-variable")
        String missingPathVariable(@PathVariable String id) {
            return id;
        }
    }
}
