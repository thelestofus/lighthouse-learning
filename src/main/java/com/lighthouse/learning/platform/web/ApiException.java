package com.lighthouse.learning.platform.web;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import org.springframework.http.HttpStatus;

public class ApiException extends RuntimeException {

    private final HttpStatus status;
    private final String problemType;
    private final Long retryAfterSeconds;
    private final Map<String, Object> properties = new LinkedHashMap<>();

    private ApiException(HttpStatus status, String problemType, String detail, Long retryAfterSeconds) {
        super(detail);
        this.status = status;
        this.problemType = problemType;
        this.retryAfterSeconds = retryAfterSeconds;
    }

    public static ApiException badRequest(String detail) {
        return new ApiException(HttpStatus.BAD_REQUEST, "bad-request", detail, null);
    }

    public static ApiException forbidden(String detail) {
        return new ApiException(HttpStatus.FORBIDDEN, "forbidden", detail, null);
    }

    public static ApiException notFound(String detail) {
        return new ApiException(HttpStatus.NOT_FOUND, "not-found", detail, null);
    }

    public static ApiException conflict(String detail) {
        return new ApiException(HttpStatus.CONFLICT, "conflict", detail, null);
    }

    public static ApiException conflict(String problemType, String detail) {
        return new ApiException(HttpStatus.CONFLICT, problemType, detail, null);
    }

    public static ApiException payloadTooLarge(String detail) {
        return new ApiException(HttpStatus.CONTENT_TOO_LARGE, "payload-too-large", detail, null);
    }

    public static ApiException badGateway(String problemType, String detail) {
        return new ApiException(HttpStatus.BAD_GATEWAY, problemType, detail, null);
    }

    public static ApiException serviceUnavailable(String problemType, String detail) {
        return new ApiException(HttpStatus.SERVICE_UNAVAILABLE, problemType, detail, null);
    }

    public static ApiException tooManyRequests(String detail, long retryAfterSeconds) {
        return new ApiException(HttpStatus.TOO_MANY_REQUESTS, "rate-limited", detail, Math.max(1, retryAfterSeconds));
    }

    public ApiException withProperty(String name, Object value) {
        properties.put(name, value);
        return this;
    }

    public Map<String, Object> properties() {
        return Map.copyOf(properties);
    }

    public HttpStatus status() {
        return status;
    }

    public String problemType() {
        return problemType;
    }

    public Optional<Long> retryAfterSeconds() {
        return Optional.ofNullable(retryAfterSeconds);
    }
}
