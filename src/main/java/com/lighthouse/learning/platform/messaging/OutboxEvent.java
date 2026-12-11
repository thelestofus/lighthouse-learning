package com.lighthouse.learning.platform.messaging;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Table(name = "outbox_event")
public class OutboxEvent {

    public static final int MAX_ATTEMPTS = 10;
    private static final long MAX_BACKOFF_SECONDS = 60;

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "event_type")
    private String eventType;

    private String payload;

    @Column(name = "correlation_id")
    private String correlationId;

    @Column(name = "created_at")
    private Instant createdAt;

    private int attempts;

    @Column(name = "next_attempt_at")
    private Instant nextAttemptAt;

    @Column(name = "sent_at")
    private Instant sentAt;

    @Column(name = "last_error_class")
    private String lastErrorClass;

    public static OutboxEvent create(String eventType, String payload, String correlationId, Instant now) {
        OutboxEvent event = new OutboxEvent();
        event.eventType = eventType;
        event.payload = payload;
        event.correlationId = correlationId;
        event.createdAt = now;
        event.nextAttemptAt = now;
        return event;
    }

    public void markSent(Instant now) {
        this.sentAt = now;
    }

    public void recordFailure(Instant now, String errorClass) {
        this.attempts++;
        this.lastErrorClass = errorClass;
        this.nextAttemptAt = now.plus(backoff());
    }

    public boolean isExhausted() {
        return attempts >= MAX_ATTEMPTS;
    }

    private Duration backoff() {
        return Duration.ofSeconds(Math.min(MAX_BACKOFF_SECONDS, 1L << Math.min(attempts - 1, 6)));
    }
}
