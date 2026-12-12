package com.lighthouse.learning.certification;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

record NewCertification(String certificationId, UUID personId, String name, String issuer, LocalDate obtainedDate,
        LocalDate expirationDate, boolean roleRelevant, boolean paid, BigDecimal costEur, String evidenceReference,
        StoredEvidence evidenceFile, String renewsCertificationId, String justification) {
}
