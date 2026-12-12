package com.lighthouse.learning.platform.http;

import org.springframework.http.HttpHeaders;
import org.springframework.web.client.HttpStatusCodeException;

public final class RetryAfter {

    private RetryAfter() {
    }

    public static long seconds(HttpStatusCodeException exception, long fallback) {
        HttpHeaders headers = exception.getResponseHeaders();
        String header = headers == null ? null : headers.getFirst(HttpHeaders.RETRY_AFTER);
        try {
            return Long.parseLong(header);
        } catch (NumberFormatException malformed) {
            return fallback;
        }
    }
}
