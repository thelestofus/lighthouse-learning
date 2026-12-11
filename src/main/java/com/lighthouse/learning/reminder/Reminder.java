package com.lighthouse.learning.reminder;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Table(name = "reminder")
class Reminder {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "manager_person_id")
    private UUID managerPersonId;

    private String message;

    @Column(name = "due_by")
    private LocalDate dueBy;

    @Column(name = "created_at")
    private Instant createdAt;

    @Column(name = "idempotency_key")
    private String idempotencyKey;

    Reminder(UUID managerPersonId, String message, LocalDate dueBy, Instant createdAt, String idempotencyKey) {
        this.managerPersonId = managerPersonId;
        this.message = message;
        this.dueBy = dueBy;
        this.createdAt = createdAt;
        this.idempotencyKey = idempotencyKey;
    }
}
