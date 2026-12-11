package com.lighthouse.learning.certification;

import com.lighthouse.learning.dataset.DatasetBatch;
import com.lighthouse.learning.dataset.DatasetImporter;
import com.lighthouse.learning.dataset.DatasetRecord;
import com.lighthouse.learning.dataset.ImportOutcome;
import com.lighthouse.learning.dataset.ImportTally;
import com.lighthouse.learning.people.PeopleDirectory;
import com.lighthouse.learning.people.Person;
import com.lighthouse.learning.platform.audit.AuditService;
import com.lighthouse.learning.platform.logging.OperationLog;
import java.math.BigDecimal;
import java.util.Locale;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@Slf4j
class CertificationsImporter implements DatasetImporter {

    private final CertificationRepository certifications;
    private final PeopleDirectory directory;
    private final CertificationWorkflow workflow;
    private final AuditService audit;

    @Override
    public String datasetType() {
        return "CERTIFICATIONS";
    }

    @Override
    public void apply(DatasetBatch batch) {
        OperationLog operation = OperationLog.start(log, "certification.import");
        ImportTally tally = new ImportTally();
        batch.records().forEach(record -> tally.add(importOne(record, !batch.initialLoad())));
        tally.report(operation, audit, datasetType());
    }

    private ImportOutcome importOne(DatasetRecord record, boolean notify) {
        Optional<String> certificationId = record.text("CertificationID");
        if (certificationId.isEmpty()) {
            return ImportOutcome.SKIPPED;
        }
        if (certifications.existsById(certificationId.get())) {
            return ImportOutcome.UNCHANGED;
        }
        Optional<CertificationState> target = record.text("ValidationState").flatMap(CertificationsImporter::stateOf);
        Optional<NewCertification> registration = toNewCertification(certificationId.get(), record);
        if (target.isEmpty() || registration.isEmpty()) {
            return ImportOutcome.SKIPPED;
        }
        settle(workflow.register(registration.get()), target.get(), notify);
        return ImportOutcome.APPLIED;
    }

    private void settle(Certification certification, CertificationState target, boolean notify) {
        if (target == CertificationState.VALIDATED) {
            workflow.validate(certification, null, null, notify);
        } else if (target == CertificationState.REJECTED) {
            workflow.reject(certification, null, null, notify);
        }
    }

    private Optional<NewCertification> toNewCertification(String certificationId, DatasetRecord record) {
        Optional<Person> owner = record.text("EmployeeEmail").flatMap(directory::personOf);
        Optional<String> name = record.text("Name");
        Optional<String> issuer = record.text("Issuer");
        Optional<String> evidenceReference = record.text("EvidenceReference");
        Optional<Boolean> roleRelevant = record.bool("RoleRelevant");
        if (owner.isEmpty() || name.isEmpty() || issuer.isEmpty() || evidenceReference.isEmpty() || roleRelevant.isEmpty()
                || record.date("ObtainedDate").isEmpty() || record.date("ExpirationDate").isEmpty()) {
            return Optional.empty();
        }
        BigDecimal cost = record.decimal("CostEUR").orElse(BigDecimal.ZERO);
        return Optional.of(new NewCertification(certificationId, owner.get().personId(), name.get(), issuer.get(),
                record.date("ObtainedDate").get(), record.date("ExpirationDate").get(), roleRelevant.get(), cost.signum() > 0,
                cost, evidenceReference.get(), null, null));
    }

    private static Optional<CertificationState> stateOf(String label) {
        return switch (label.toLowerCase(Locale.ROOT)) {
            case "validated" -> Optional.of(CertificationState.VALIDATED);
            case "pending" -> Optional.of(CertificationState.PENDING_VALIDATION);
            case "rejected" -> Optional.of(CertificationState.REJECTED);
            default -> Optional.empty();
        };
    }
}
