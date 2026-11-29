package dev.stablecoin.agent.answering.application.controller;

import static dev.stablecoin.agent.answering.application.controller.ErrorCodes.BAD_REQUEST_CODE;
import static dev.stablecoin.agent.answering.application.controller.ErrorCodes.INTERNAL_ERROR_CODE;
import static dev.stablecoin.agent.answering.application.controller.ErrorCodes.NOT_FOUND_CODE;
import static org.springframework.http.HttpStatus.BAD_REQUEST;
import static org.springframework.http.HttpStatus.INTERNAL_SERVER_ERROR;
import static org.springframework.http.HttpStatus.NOT_FOUND;

import dev.stablecoin.agent.answering.api.model.common.ApiError;
import lombok.extern.slf4j.Slf4j;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;
import org.springframework.core.MethodParameter;
import org.springframework.core.annotation.MergedAnnotation;
import org.springframework.core.annotation.MergedAnnotations;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.Errors;
import org.springframework.validation.method.ParameterErrors;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.ServletWebRequest;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;
import org.springframework.web.util.WebUtils;

/**
 * Turns every exception raised while Spring MVC handles a request into an {@link ApiError} (coding-standards §3.2).
 * Spring MVC's own exceptions keep the status the base class gives them.
 */
@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

    private static final String INVALID_REQUEST_CONTENT = "Invalid request content";

    // @Valid on a request body, when no other parameter of the method has a constraint.
    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(
            MethodArgumentNotValidException ex, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        return validationError(fieldErrors(ex.getBindingResult(), new LinkedHashMap<>()), headers);
    }

    // Built-in method validation: a constraint on any parameter (or on the return value).
    // Errors of a @Valid body in the same method arrive here too, not in handleMethodArgumentNotValid.
    @Override
    protected ResponseEntity<Object> handleHandlerMethodValidationException(
            HandlerMethodValidationException ex, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        if (ex.isForReturnValue()) {
            return handleExceptionInternal(ex, null, headers, INTERNAL_SERVER_ERROR, request); // our bug: 500, logged
        }
        var errors = new LinkedHashMap<String, List<String>>();
        for (var result : ex.getParameterValidationResults()) {
            if (result instanceof ParameterErrors bodyErrors) {
                fieldErrors(bodyErrors, errors); // a @Valid object: keyed by field path
            } else {
                result.getResolvableErrors()
                        .forEach(error -> errors.computeIfAbsent(
                                        requestName(result.getMethodParameter()), key -> new ArrayList<>())
                                .add(error.getDefaultMessage())); // a path, query or header value: its request name
            }
        }
        // No cross-parameter constraints are used yet; map getCrossParameterValidationResults() with the first one.
        return validationError(errors, headers);
    }

    // Every other exception Spring MVC raises (404, 405, 415, unreadable body, missing path variable...):
    // keep its status, answer with the reason phrase only.
    @Override
    protected @Nullable ResponseEntity<Object> handleExceptionInternal(
            Exception ex, @Nullable Object body, HttpHeaders headers, HttpStatusCode statusCode, WebRequest request) {
        if (request instanceof ServletWebRequest servletRequest
                && servletRequest.getResponse() != null
                && servletRequest.getResponse().isCommitted()) {
            return null; // same as the base class: nothing can be written any more
        }
        var status = Optional.ofNullable(HttpStatus.resolve(statusCode.value())).orElse(INTERNAL_SERVER_ERROR);
        if (status.is5xxServerError()) {
            request.setAttribute(WebUtils.ERROR_EXCEPTION_ATTRIBUTE, ex, WebRequest.SCOPE_REQUEST); // as the base does
            log.error("Request failed: ", ex);
        }
        var code = status.is5xxServerError()
                ? INTERNAL_ERROR_CODE
                : status == NOT_FOUND ? NOT_FOUND_CODE : BAD_REQUEST_CODE;
        return ResponseEntity.status(status)
                .headers(headers)
                .body(toError(status.getReasonPhrase(), code, status, null));
    }

    // Domain exceptions: one @ExceptionHandler per exception type, each with one status and one code,
    // added by the epic that introduces the exception (coding-standards §3.2).

    // Security (E5): map AccessDeniedException to 403 and AuthenticationException to 401 here before any endpoint
    // relies on method security (@RolesAllowed). Until then the catch-all below would answer them with 500.

    // Anything unmapped, including a domain exception with no mapping yet: a sanitized 500.
    @ExceptionHandler(Exception.class)
    ResponseEntity<Object> handleUnmapped(Exception ex) {
        log.error("Unmapped exception: ", ex);
        return ResponseEntity.status(INTERNAL_SERVER_ERROR)
                .body(toError(
                        INTERNAL_SERVER_ERROR.getReasonPhrase(), INTERNAL_ERROR_CODE, INTERNAL_SERVER_ERROR, null));
    }

    private ResponseEntity<Object> validationError(Map<String, List<String>> errors, HttpHeaders headers) {
        return ResponseEntity.status(BAD_REQUEST)
                .headers(headers)
                .body(toError(INVALID_REQUEST_CONTENT, BAD_REQUEST_CODE, BAD_REQUEST, errors));
    }

    private static Map<String, List<String>> fieldErrors(Errors source, Map<String, List<String>> errors) {
        source.getFieldErrors()
                .forEach(error -> errors.computeIfAbsent(error.getField(), key -> new ArrayList<>())
                        .add(error.getDefaultMessage()));
        source.getGlobalErrors()
                .forEach(error -> errors.computeIfAbsent(error.getObjectName(), key -> new ArrayList<>())
                        .add(error.getDefaultMessage()));
        return errors;
    }

    // The name the client used: the @PathVariable, @RequestParam or @RequestHeader name (MergedAnnotation resolves
    // the value/name alias), else the Java parameter name, which -parameters provides.
    private static String requestName(MethodParameter parameter) {
        var annotations = MergedAnnotations.from(parameter.getParameterAnnotations());
        return Stream.of(PathVariable.class, RequestParam.class, RequestHeader.class)
                .map(annotations::get)
                .filter(MergedAnnotation::isPresent)
                .map(annotation -> annotation.getString("name"))
                .filter(name -> !name.isEmpty())
                .findFirst()
                .orElse(parameter.getParameterName());
    }

    private static ApiError toError(
            String message, String code, HttpStatus status, @Nullable Map<String, List<String>> errors) {
        return ApiError.builder()
                .code(code)
                .status(status.getReasonPhrase())
                .message(status.is5xxServerError() ? status.getReasonPhrase() : message)
                .details(
                        errors == null || errors.isEmpty()
                                ? null
                                : ApiError.Detail.builder().errors(errors).build())
                .build();
    }
}
