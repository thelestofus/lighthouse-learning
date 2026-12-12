package com.lighthouse.learning.assistant;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import tools.jackson.databind.JsonNode;

final class UsageTracker {

    private final AssistantUsageRecorder recorder;
    private final Clock clock;
    private final UsageContext context;
    private final Instant askedAt;
    private final AtomicBoolean finished = new AtomicBoolean();
    private volatile UUID conversationId;
    private volatile UUID turnId;
    private volatile AnswerMetrics metrics;

    UsageTracker(AssistantUsageRecorder recorder, Clock clock, UUID conversationId, UsageContext context) {
        this.recorder = recorder;
        this.clock = clock;
        this.conversationId = conversationId;
        this.context = context;
        this.askedAt = clock.instant();
        this.metrics = AnswerMetrics.none(context.policyModel());
    }

    void received(JsonNode answer) {
        metrics = AnswerMetrics.of(answer, context.policyModel());
    }

    void stored(ConversationStore.RecordedTurn turn) {
        conversationId = turn.conversationId();
        turnId = turn.turnId();
    }

    void answered() {
        finish(metrics.refused() ? UsageOutcome.REFUSED : UsageOutcome.ANSWERED);
    }

    void finish(UsageOutcome outcome) {
        if (!finished.compareAndSet(false, true)) {
            return;
        }
        long durationMs = Duration.between(askedAt, clock.instant()).toMillis();
        recorder.write(new AssistantUsage(turnId, conversationId, context, askedAt, metrics, durationMs, outcome));
    }
}
