package com.lighthouse.learning.platform.web;

import java.net.URI;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.boot.json.JsonWriter;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;

public final class Problems {

    public static final String MEDIA_TYPE = "application/problem+json";
    private static final String TYPE_BASE = "https://lighthouse.local/problems/";
    private static final JsonWriter<Map<String, Object>> WRITER = JsonWriter.standard();

    private Problems() {
    }

    public static ProblemDetail of(HttpStatus status, String type, String detail, String instance) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
        problem.setType(URI.create(TYPE_BASE + type));
        problem.setTitle(status.getReasonPhrase());
        problem.setInstance(URI.create(instance));
        problem.setProperty("correlationId", CorrelationId.current());
        return problem;
    }

    public static String json(HttpStatus status, String type, String detail, String instance) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("type", TYPE_BASE + type);
        body.put("title", status.getReasonPhrase());
        body.put("status", status.value());
        body.put("detail", detail);
        body.put("instance", instance);
        body.put("correlationId", CorrelationId.current());
        return WRITER.writeToString(body);
    }
}
