package com.lighthouse.learning.certification;

import com.lighthouse.learning.platform.audit.AuditService;
import com.lighthouse.learning.platform.logging.OperationLog;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Slf4j
public class CertificationExpiryService {

    static final int BATCH_SIZE = 100;

    private final CertificationRepository certifications;
    private final CertificationWorkflow workflow;
    private final AuditService audit;
    private final Clock clock;

    @Transactional
    public int expireBatch() {
        OperationLog operation = OperationLog.start(log, "certification.expire");
        List<Certification> due = certifications.lockExpiredBefore(LocalDate.now(clock), PageRequest.of(0, BATCH_SIZE));
        List<Certification> notified = due.stream().filter(this::expiredAfterEntering).toList();
        due.forEach(certification -> workflow.expire(certification, notified.contains(certification)));
        if (!due.isEmpty()) {
            audit.recordSystem(operation.name(), "certification", "batch", "success", Map.of("count", String.valueOf(due.size())));
        }
        operation.success(Map.of("count", due.size(), "notified", notified.size(), "silent", due.size() - notified.size()));
        return due.size();
    }

    private boolean expiredAfterEntering(Certification certification) {
        LocalDate enteredOn = LocalDate.ofInstant(certification.getCreatedAt(), ZoneOffset.UTC);
        return !certification.getExpirationDate().isBefore(enteredOn);
    }
}
