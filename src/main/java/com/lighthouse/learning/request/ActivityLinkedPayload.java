package com.lighthouse.learning.request;

import java.math.BigDecimal;

record ActivityLinkedPayload(String requestId, String activityId, Boolean completed, BigDecimal progressPercent,
        BigDecimal observedHours) {

    boolean showsProgress() {
        return Boolean.TRUE.equals(completed) || isPositive(progressPercent) || isPositive(observedHours);
    }

    private static boolean isPositive(BigDecimal value) {
        return value != null && value.signum() > 0;
    }
}
