package com.lighthouse.learning.platform.audit;

import com.lighthouse.learning.platform.persistence.JsonMapConverter;
import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Table(name = "audit_event")
public class AuditEvent {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "occurred_at")
    private Instant occurredAt;

    @Column(name = "actor_subject")
    private String actorSubject;

    @Column(name = "actor_username")
    private String actorUsername;

    @Column(name = "actor_role")
    private String actorRole;

    private String action;

    @Column(name = "target_type")
    private String targetType;

    @Column(name = "target_id")
    private String targetId;

    private String outcome;

    @Column(name = "correlation_id")
    private String correlationId;

    @Convert(converter = JsonMapConverter.class)
    private Map<String, String> details;

    AuditEvent(Instant occurredAt, String correlationId, AuditActor actor, AuditEntry entry) {
        this.occurredAt = occurredAt;
        this.correlationId = correlationId;
        this.actorSubject = actor.subject();
        this.actorUsername = actor.username();
        this.actorRole = actor.role();
        this.action = entry.action();
        this.targetType = entry.targetType();
        this.targetId = entry.targetId();
        this.outcome = entry.outcome();
        this.details = entry.details();
    }
}
