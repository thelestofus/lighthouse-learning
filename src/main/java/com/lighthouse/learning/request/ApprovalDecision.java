package com.lighthouse.learning.request;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Table(name = "approval_decision")
public class ApprovalDecision {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "request_id")
    private String requestId;

    private int sequence;

    @Enumerated(EnumType.STRING)
    private RequestStage stage;

    @Enumerated(EnumType.STRING)
    private DecisionKind decision;

    @Column(name = "decider_person_id")
    private UUID deciderPersonId;

    @Column(name = "decider_role")
    private String deciderRole;

    private String comment;

    @Column(name = "approval_id")
    private String approvalId;

    @Column(name = "decided_at")
    private Instant decidedAt;

    ApprovalDecision(String requestId, int sequence, RequestStage stage, DecisionInput input) {
        this.requestId = requestId;
        this.sequence = sequence;
        this.stage = stage;
        this.decision = input.kind();
        this.deciderPersonId = input.deciderPersonId();
        this.deciderRole = stage.name();
        this.comment = input.comment();
        this.approvalId = input.approvalId();
        this.decidedAt = input.decidedAt();
    }
}
