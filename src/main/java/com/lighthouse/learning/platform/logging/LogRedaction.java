package com.lighthouse.learning.platform.logging;

import java.util.regex.Pattern;

public final class LogRedaction {

    private static final int MAX_LENGTH = 2000;
    private static final Pattern JWT = Pattern.compile("eyJ[A-Za-z0-9_-]{5,}\\.[A-Za-z0-9_-]{5,}\\.[A-Za-z0-9_-]*");
    private static final Pattern BEARER = Pattern.compile("(?i)bearer\\s+[A-Za-z0-9._~+/=-]+");
    private static final Pattern SECRET_ASSIGNMENT = Pattern.compile(
            "(?i)(password|passwd|pwd|secret|token|api[_-]?key|authorization|cookie)(\\s*[=:]\\s*)([^\\s,;&]+)");
    private static final Pattern EMAIL = Pattern.compile("[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}");

    private LogRedaction() {
    }

    public static String redact(String value) {
        if (value == null) {
            return null;
        }
        String result = JWT.matcher(value).replaceAll("[redacted-token]");
        result = BEARER.matcher(result).replaceAll("Bearer [redacted]");
        result = SECRET_ASSIGNMENT.matcher(result).replaceAll("$1$2[redacted]");
        result = EMAIL.matcher(result).replaceAll("[redacted-email]");
        if (result.length() > MAX_LENGTH) {
            return result.substring(0, MAX_LENGTH) + "...[truncated]";
        }
        return result;
    }
}
