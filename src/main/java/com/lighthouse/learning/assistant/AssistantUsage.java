package com.lighthouse.learning.assistant;

import java.time.Instant;
import java.util.UUID;

record AssistantUsage(UUID turnId, UUID conversationId, UsageContext context, Instant askedAt, AnswerMetrics metrics, long durationMs,
        UsageOutcome outcome) {
}
