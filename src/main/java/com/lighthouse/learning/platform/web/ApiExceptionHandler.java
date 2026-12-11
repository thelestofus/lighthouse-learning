package com.lighthouse.learning.platform.web;

import com.lighthouse.learning.platform.security.ReasonedAccessDeniedException;
import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.validation.FieldError;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingRequestHeaderException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.MultipartException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

@RestControllerAdvice
public class ApiExceptionHandler {

    private static final Logger LOG = LoggerFactory.getLogger(ApiExceptionHandler.class);

    @ExceptionHandler(ApiException.class)
    ResponseEntity<ProblemDetail> handleApi(ApiException exception, HttpServletRequest request) {
        ResponseEntity.BodyBuilder builder = ResponseEntity.status(exception.status());
        exception.retryAfterSeconds().ifPresent(seconds -> builder.header(HttpHeaders.RETRY_AFTER, String.valueOf(seconds)));
        ProblemDetail body = Problems.of(exception.status(), exception.problemType(), exception.getMessage(), request.getRequestURI());
        exception.properties().forEach(body::setProperty);
        LOG.atInfo()
                .addKeyValue("operation", "http.request")
                .addKeyValue("outcome", "rejected")
                .addKeyValue("status", exception.status().value())
                .addKeyValue("reason", exception.problemType())
                .addKeyValue("route", RouteNames.of(request))
                .log("http.rejected");
        return builder.body(body);
    }

    @ExceptionHandler(ObjectOptimisticLockingFailureException.class)
    ResponseEntity<ProblemDetail> handleConcurrentUpdate(ObjectOptimisticLockingFailureException exception, HttpServletRequest request) {
        return problem(HttpStatus.CONFLICT, "state-changed", "The resource was changed by another request.", request);
    }

    @ExceptionHandler(AccessDeniedException.class)
    ResponseEntity<ProblemDetail> handleDenied(AccessDeniedException exception, HttpServletRequest request) {
        LOG.atWarn()
                .addKeyValue("operation", "security.authorization")
                .addKeyValue("outcome", "denied")
                .addKeyValue("reason", exception instanceof ReasonedAccessDeniedException reasoned ? reasoned.reason() : "insufficient_role")
                .addKeyValue("route", RouteNames.of(request))
                .log("security.denied");
        return problem(HttpStatus.FORBIDDEN, "forbidden", "This operation is not available for the current role.", request);
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ResponseEntity<ProblemDetail> handleInvalidBody(MethodArgumentNotValidException exception, HttpServletRequest request) {
        List<Map<String, String>> errors = exception.getBindingResult().getFieldErrors().stream()
                .map(ApiExceptionHandler::fieldError)
                .toList();
        ProblemDetail body = Problems.of(HttpStatus.BAD_REQUEST, "bad-request", "The request is invalid.", request.getRequestURI());
        body.setProperty("errors", errors);
        return ResponseEntity.badRequest().body(body);
    }

    @ExceptionHandler({
        HandlerMethodValidationException.class,
        MissingServletRequestParameterException.class,
        MissingRequestHeaderException.class,
        HttpMessageNotReadableException.class,
        MissingServletRequestPartException.class,
        MethodArgumentTypeMismatchException.class,
        MultipartException.class
    })
    ResponseEntity<ProblemDetail> handleBadRequest(Exception exception, HttpServletRequest request) {
        if (exception instanceof MaxUploadSizeExceededException) {
            return problem(HttpStatus.CONTENT_TOO_LARGE, "payload-too-large", "The upload exceeds the size limit.", request);
        }
        return problem(HttpStatus.BAD_REQUEST, "bad-request", "The request is invalid.", request);
    }

    @ExceptionHandler(NoResourceFoundException.class)
    ResponseEntity<ProblemDetail> handleNotFound(NoResourceFoundException exception, HttpServletRequest request) {
        return problem(HttpStatus.NOT_FOUND, "not-found", "The resource does not exist.", request);
    }

    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    ResponseEntity<ProblemDetail> handleMethod(HttpRequestMethodNotSupportedException exception, HttpServletRequest request) {
        return problem(HttpStatus.METHOD_NOT_ALLOWED, "method-not-allowed", "The method is not supported.", request);
    }

    @ExceptionHandler(Exception.class)
    ResponseEntity<ProblemDetail> handleUnexpected(Exception exception, HttpServletRequest request) {
        LOG.atError()
                .setCause(exception)
                .addKeyValue("operation", "http.unhandled")
                .addKeyValue("outcome", "error")
                .addKeyValue("route", RouteNames.of(request))
                .addKeyValue("errorClass", exception.getClass().getName())
                .log("http.unhandled");
        return problem(HttpStatus.INTERNAL_SERVER_ERROR, "internal", "Unexpected error.", request);
    }

    private static ResponseEntity<ProblemDetail> problem(HttpStatus status, String type, String detail, HttpServletRequest request) {
        return ResponseEntity.status(status).body(Problems.of(status, type, detail, request.getRequestURI()));
    }

    private static Map<String, String> fieldError(FieldError error) {
        return Map.of("field", error.getField(), "reason", String.valueOf(error.getDefaultMessage()));
    }
}
