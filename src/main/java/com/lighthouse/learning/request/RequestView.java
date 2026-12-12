package com.lighthouse.learning.request;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public record RequestView(String id, UUID personId, String person, String businessUnit, String courseId, String course,
        String provider, BigDecimal durationHours, BigDecimal costEur, String currency, boolean paid, LocalDate sent,
        String justification, RequestState state, RequestStage stage, long version, Instant waitingSince,
        Instant closedOn, String manager, List<StepView> steps, List<DecisionView> decisions, String certificationId,
        String certificationName) {

    public record StepView(RequestStage role, String status, String actor, Instant date) {
    }

    public record DecisionView(int sequence, RequestStage role, DecisionKind outcome, String decider, String comment,
            Instant date) {
    }
}
