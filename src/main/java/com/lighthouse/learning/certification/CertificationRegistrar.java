package com.lighthouse.learning.certification;

import com.lighthouse.learning.platform.audit.AuditService;
import com.lighthouse.learning.platform.security.AuthenticatedUser;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@RequiredArgsConstructor
class CertificationRegistrar {

    private final CertificationWorkflow workflow;
    private final AuditService audit;

    @Transactional
    Certification register(AuthenticatedUser user, NewCertification registration) {
        Certification certification = workflow.register(registration);
        audit.record(user, "certification.register", "certification", certification.getCertificationId(), "success",
                Map.of("evidence", registration.evidenceFile() == null ? "reference" : "file"));
        return certification;
    }
}
