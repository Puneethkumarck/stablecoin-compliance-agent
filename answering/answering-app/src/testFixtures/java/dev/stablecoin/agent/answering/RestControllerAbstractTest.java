package dev.stablecoin.agent.answering;

import static org.assertj.core.api.Assertions.assertThat;

import dev.stablecoin.agent.answering.api.model.common.ApiError;
import lombok.SneakyThrows;
import tools.jackson.databind.json.JsonMapper;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

/**
 * Base class for controller tests: the full context with MockMvc, and assertions on Answering's error format
 * (testing-standards §8). {@code withRole()} and {@code assertForbiddenApiError()} arrive with Spring Security in E5.
 */
@AutoConfigureMockMvc
public abstract class RestControllerAbstractTest extends FullContextIntegrationTest {

    @Autowired
    protected MockMvc mockMvc;

    @Autowired
    private JsonMapper jsonMapper;

    /** Asserts the response status and an {@link ApiError} body with no field-level details. */
    protected void assertApiError(MvcResult mvcResult, HttpStatus status, String code, String message) {
        assertApiError(mvcResult, status, code, message, null);
    }

    /** Asserts the response status and an {@link ApiError} body whose details hold these field-level errors. */
    protected void assertApiError(
            MvcResult mvcResult, HttpStatus status, String code, String message, Map<String, List<String>> errors) {
        var expected = new ErrorResponse(
                status.value(),
                ApiError.builder()
                        .code(code)
                        .status(status.getReasonPhrase())
                        .message(message)
                        .details(
                                errors == null
                                        ? null
                                        : ApiError.Detail.builder()
                                                .errors(errors)
                                                .build())
                        .build());

        var actual = new ErrorResponse(mvcResult.getResponse().getStatus(), readResponse(mvcResult, ApiError.class));

        assertThat(actual)
                .usingRecursiveComparison()
                .ignoringFields("body.details.documentLink")
                .ignoringCollectionOrder()
                .isEqualTo(expected);
    }

    /** Reads the response body with the context's own JSON mapper. */
    @SneakyThrows
    protected <T> T readResponse(MvcResult mvcResult, Class<T> type) {
        return jsonMapper.readValue(mvcResult.getResponse().getContentAsByteArray(), type);
    }

    private record ErrorResponse(int httpStatus, ApiError body) {}
}
