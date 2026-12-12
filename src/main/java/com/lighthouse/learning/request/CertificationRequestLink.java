package com.lighthouse.learning.request;

public record CertificationRequestLink(String certificationId, String requestId, RequestState state, RequestStage stage) {

    static CertificationRequestLink of(TrainingRequest request) {
        return new CertificationRequestLink(request.getCertificationId(), request.getRequestId(), request.getState(),
                request.getStage());
    }
}
