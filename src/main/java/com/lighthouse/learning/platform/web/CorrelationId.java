package com.lighthouse.learning.platform.web;

import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;
import org.slf4j.MDC;

public final class CorrelationId {

    public static final String HEADER = "X-Correlation-Id";
    public static final String MDC_KEY = "correlationId";
    private static final Pattern VALID = Pattern.compile("[A-Za-z0-9._-]{8,64}");

    private CorrelationId() {
    }

    public static String acceptOrCreate(String candidate) {
        return Optional.ofNullable(candidate)
                .filter(value -> VALID.matcher(value).matches())
                .orElseGet(() -> UUID.randomUUID().toString());
    }

    public static String current() {
        return Optional.ofNullable(MDC.get(MDC_KEY)).orElse("none");
    }
}
