package com.lighthouse.learning.request;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Table(name = "training_request")
public class TrainingRequest {

    static final String CURRENCY = "EUR";

    @Id
    @Column(name = "request_id")
    private String requestId;

    @Column(name = "requester_person_id")
    private UUID requesterPersonId;

    @Column(name = "course_id")
    private String courseId;

    @Column(name = "certification_id")
    private String certificationId;

    @Column(name = "request_date")
    private LocalDate requestDate;

    @Column(name = "cost_eur")
    private BigDecimal costEur;

    private String currency;

    private boolean paid;

    private String justification;

    @Enumerated(EnumType.STRING)
    private RequestState state;

    @Enumerated(EnumType.STRING)
    private RequestStage stage;

    @Column(name = "created_at")
    private Instant createdAt;

    @Column(name = "updated_at")
    private Instant updatedAt;

    @Version
    private Long version;

    static TrainingRequest open(NewRequest request, Instant now) {
        TrainingRequest opened = new TrainingRequest();
        opened.requestId = request.requestId();
        opened.requesterPersonId = request.requester().personId();
        opened.courseId = request.courseId();
        opened.certificationId = request.certificationId();
        opened.requestDate = request.requestDate();
        opened.costEur = request.costEur();
        opened.currency = CURRENCY;
        opened.paid = request.costEur().signum() > 0;
        opened.justification = request.justification();
        opened.state = RequestState.PENDING;
        opened.stage = RequestStage.MANAGER;
        opened.createdAt = now;
        opened.updatedAt = now;
        return opened;
    }

    boolean isPending() {
        return state == RequestState.PENDING;
    }

    boolean hasPassedFinance() {
        return paid && (state == RequestState.APPROVED || state == RequestState.IMPLEMENTED);
    }

    void approve(Instant now) {
        requirePending();
        this.stage = stage.next(paid).orElse(null);
        if (stage == null) {
            this.state = RequestState.APPROVED;
        }
        this.updatedAt = now;
    }

    void reject(Instant now) {
        requirePending();
        this.state = RequestState.REJECTED;
        this.stage = null;
        this.updatedAt = now;
    }

    void implement(Instant now) {
        if (state != RequestState.APPROVED) {
            throw new IllegalStateException("Only an approved request can be implemented");
        }
        this.state = RequestState.IMPLEMENTED;
        this.updatedAt = now;
    }

    private void requirePending() {
        if (!isPending()) {
            throw new IllegalStateException("The request is no longer pending");
        }
    }
}
