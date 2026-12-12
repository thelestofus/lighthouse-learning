package com.lighthouse.learning.request;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

record RequestChangedPayload(String requestId, UUID personId, String courseId, String certificationId, LocalDate requestDate, BigDecimal costEur,
        boolean paid, RequestState state, RequestStage stage) {

    static RequestChangedPayload of(TrainingRequest request) {
        return new RequestChangedPayload(request.getRequestId(), request.getRequesterPersonId(), request.getCourseId(),
                request.getCertificationId(), request.getRequestDate(), request.getCostEur(), request.isPaid(), request.getState(),
                request.getStage());
    }
}
