package com.lighthouse.learning.platform.logging;

import java.util.Map;
import java.util.Set;

public final class LogFields {

    public static final Set<String> ALLOWED = Set.of(
            "correlationId", "operation", "outcome", "method", "route", "status", "durationMs",
            "eventId", "eventType", "deliveryAttempt", "queue", "exchange", "routingKey",
            "batchId", "fileId", "provider", "filesTotal", "filesProcessed",
            "rowsRead", "recordsCreated", "recordsUpdated", "recordsUnchanged", "rowsRejected", "rowsWithWarnings",
            "errorClass", "dependency", "objectKey", "role", "reason", "limit", "retryAfterSeconds",
            "model", "tool", "inputTokens", "outputTokens", "count", "attempt",
            "courseId", "requestId", "datasetType", "stage", "state", "recordsSkipped", "recordsRejected",
            "certificationId", "assignmentId", "pathId", "sizeBytes", "inputCharacters", "mode", "reminderId", "notified", "silent");

    private LogFields() {
    }

    public static void copyAllowed(String key, Object value, Map<String, Object> target) {
        if (key == null || value == null || !ALLOWED.contains(key)) {
            return;
        }
        if (value instanceof Number || value instanceof Boolean) {
            target.put(key, value);
            return;
        }
        target.put(key, LogRedaction.redact(String.valueOf(value)));
    }
}
