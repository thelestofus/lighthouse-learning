package com.lighthouse.learning.platform.messaging;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.event.Level;

@Slf4j
class DeliveryLog {

    private final UUID eventId;
    private final String eventType;
    private final String queue;
    private final int attempt;
    private final Clock clock;
    private final Instant started;

    DeliveryLog(UUID eventId, String eventType, String queue, int attempt, Clock clock) {
        this.eventId = eventId;
        this.eventType = eventType;
        this.queue = queue;
        this.attempt = attempt;
        this.clock = clock;
        this.started = clock.instant();
    }

    void success() {
        write(Level.INFO, "success", null, null);
    }

    void duplicate() {
        write(Level.INFO, "duplicate", null, null);
    }

    void deadLettered(String reason, Throwable cause) {
        write(Level.ERROR, "dead_lettered", reason, cause);
    }

    void retry(Throwable cause) {
        write(Level.WARN, "retry", "handler_failed", cause);
    }

    void retryLater(Throwable cause) {
        write(Level.WARN, "retry", "infrastructure_unavailable", cause);
    }

    private void write(Level level, String outcome, String reason, Throwable cause) {
        log.atLevel(level)
                .setCause(level == Level.ERROR ? cause : null)
                .addKeyValue("operation", "event.consume")
                .addKeyValue("outcome", outcome)
                .addKeyValue("eventId", eventId)
                .addKeyValue("eventType", eventType)
                .addKeyValue("queue", queue)
                .addKeyValue("deliveryAttempt", attempt)
                .addKeyValue("reason", reason)
                .addKeyValue("errorClass", cause == null ? null : cause.getClass().getName())
                .addKeyValue("durationMs", Duration.between(started, clock.instant()).toMillis())
                .log("event.consume");
    }
}
