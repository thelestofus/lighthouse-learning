package com.lighthouse.learning.assistant;

enum UsageOutcome {
    ANSWERED,
    REFUSED,
    FAILED,
    RATE_LIMITED;

    String value() {
        return name().toLowerCase();
    }
}
