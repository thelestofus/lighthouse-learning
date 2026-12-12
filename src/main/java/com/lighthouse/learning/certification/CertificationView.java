package com.lighthouse.learning.certification;

import com.lighthouse.learning.request.RequestStage;
import com.lighthouse.learning.request.RequestState;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public record CertificationView(String id, UUID personId, String person, String name, String issuer, LocalDate obtainedDate,
        LocalDate expirationDate, boolean roleRelevant, boolean paid, BigDecimal costEur, CertificationState state,
        String evidenceReference, boolean hasEvidenceFile, String evidenceFileName, String evidenceContentType,
        String renewsCertificationId, Instant decidedAt, String decisionComment, Instant createdAt, long version,
        String requestId, RequestState requestState, RequestStage requestStage, LocalDate validatedOn, String renewedBy) {
}
