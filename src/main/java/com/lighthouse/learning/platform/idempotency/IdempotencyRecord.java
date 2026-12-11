package com.lighthouse.learning.platform.idempotency;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;
import java.io.Serializable;
import java.time.Instant;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@IdClass(IdempotencyRecord.Key.class)
@Table(name = "idempotency_key")
class IdempotencyRecord {

    @Id
    private String subject;

    @Id
    @Column(name = "idempotency_key")
    private String idempotencyKey;

    @Id
    @Column(name = "request_id")
    private String scopeId;

    private String response;

    @Column(name = "created_at")
    private Instant createdAt;

    IdempotencyRecord(String subject, String idempotencyKey, String scopeId, String response, Instant createdAt) {
        this.subject = subject;
        this.idempotencyKey = idempotencyKey;
        this.scopeId = scopeId;
        this.response = response;
        this.createdAt = createdAt;
    }

    record Key(String subject, String idempotencyKey, String scopeId) implements Serializable {
    }
}
