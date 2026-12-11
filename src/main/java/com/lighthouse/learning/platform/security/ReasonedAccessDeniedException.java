package com.lighthouse.learning.platform.security;

import org.springframework.security.access.AccessDeniedException;

public class ReasonedAccessDeniedException extends AccessDeniedException {

    private final String reason;

    public ReasonedAccessDeniedException(String message, String reason) {
        super(message);
        this.reason = reason;
    }

    public String reason() {
        return reason;
    }
}
