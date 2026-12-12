package com.lighthouse.learning.certification;

import java.time.LocalDate;
import java.util.UUID;

record CertificationEventPayload(String certificationId, UUID personId, String emailKey, String name, String issuer,
        LocalDate obtainedDate, LocalDate expirationDate, boolean roleRelevant, CertificationState validationState,
        String renewsCertificationId, LocalDate validatedOn) {

    static CertificationEventPayload of(Certification certification, String emailKey) {
        return new CertificationEventPayload(certification.getCertificationId(), certification.getPersonId(), emailKey,
                certification.getName(), certification.getIssuer(), certification.getObtainedDate(),
                certification.getExpirationDate(), certification.isRoleRelevant(), certification.getState(),
                certification.getRenewsCertificationId(), certification.getValidatedOn());
    }
}
