package com.lighthouse.learning.certification;

import com.lighthouse.learning.people.Person;
import com.lighthouse.learning.platform.logging.OperationLog;
import com.lighthouse.learning.platform.security.AuthenticatedUser;
import com.lighthouse.learning.platform.storage.EvidenceStorage;
import com.lighthouse.learning.platform.storage.EvidenceStorageException;
import com.lighthouse.learning.platform.web.ApiException;
import java.math.BigDecimal;
import java.util.Map;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

@Service
@RequiredArgsConstructor
@Slf4j
public class CertificationService {

    private final CertificationRegistrar registrar;
    private final CertificationRepository certifications;
    private final CertificationViewAssembler assembler;
    private final EvidenceUploadLimit uploadLimit;
    private final EvidenceStorage storage;

    public CertificationView register(AuthenticatedUser user, Person owner, CertificationCommand command, MultipartFile file) {
        OperationLog operation = OperationLog.start(log, "certification.register");
        boolean hasFile = file != null && !file.isEmpty();
        requireValid(owner, command, hasFile);
        StoredEvidence stored = hasFile ? store(operation, owner, file) : null;
        Certification registered = persist(user, owner, newCertification(owner, command, stored), stored);
        operation.success(Map.of("certificationId", registered.getCertificationId(), "state", registered.getState().name()));
        return assembler.assemble(registered);
    }

    private void requireValid(Person owner, CertificationCommand command, boolean hasFile) {
        boolean hasReference = StringUtils.hasText(command.evidenceReference());
        if (hasReference == hasFile) {
            throw ApiException.badRequest("Provide either an evidence reference or an evidence file.");
        }
        if (command.expirationDate().isBefore(command.obtainedDate())) {
            throw ApiException.badRequest("The expiration date cannot be before the obtained date.");
        }
        if (Boolean.TRUE.equals(command.paid()) && (command.costEur() == null || command.costEur().signum() <= 0)) {
            throw ApiException.badRequest("A paid certification requires a cost greater than zero.");
        }
        requireOwnRenewal(owner, command);
    }

    private void requireOwnRenewal(Person owner, CertificationCommand command) {
        if (StringUtils.hasText(command.renewsCertificationId())) {
            certifications.findById(command.renewsCertificationId().strip())
                    .filter(renewed -> renewed.getPersonId().equals(owner.personId()))
                    .orElseThrow(() -> ApiException.badRequest("The renewed certification must be one of your own certifications."));
        }
    }

    private StoredEvidence store(OperationLog operation, Person owner, MultipartFile file) {
        uploadLimit.require(owner.personId());
        EvidenceUpload upload = EvidenceUpload.of(file);
        String objectKey = "certifications/" + UUID.randomUUID();
        try {
            storage.put(objectKey, upload.content(), upload.contentType());
        } catch (EvidenceStorageException exception) {
            operation.write("failed", Map.of("errorClass", exception.getClass().getName(), "objectKey", objectKey));
            throw ApiException.badGateway("storage-unavailable", "The evidence could not be stored. Try again later.");
        }
        return new StoredEvidence(objectKey, upload.sha256(), upload.contentType(), upload.fileName());
    }

    private Certification persist(AuthenticatedUser user, Person owner, NewCertification registration, StoredEvidence stored) {
        try {
            return registrar.register(user, owner, registration);
        } catch (RuntimeException exception) {
            discard(stored);
            throw exception;
        }
    }

    private void discard(StoredEvidence stored) {
        if (stored == null) {
            return;
        }
        try {
            storage.delete(stored.objectKey());
        } catch (EvidenceStorageException exception) {
            log.atWarn()
                    .addKeyValue("operation", "certification.evidence.discard")
                    .addKeyValue("outcome", "failed")
                    .addKeyValue("objectKey", stored.objectKey())
                    .addKeyValue("errorClass", exception.getClass().getName())
                    .log("certification.evidence.discard");
        }
    }

    private static NewCertification newCertification(Person owner, CertificationCommand command, StoredEvidence stored) {
        return new NewCertification(CertificationIds.next(), owner.personId(), command.name().strip(), command.issuer().strip(),
                command.obtainedDate(), command.expirationDate(), command.roleRelevant(), Boolean.TRUE.equals(command.paid()),
                command.costEur() == null ? BigDecimal.ZERO : command.costEur(),
                StringUtils.hasText(command.evidenceReference()) ? command.evidenceReference().strip() : null,
                stored, StringUtils.hasText(command.renewsCertificationId()) ? command.renewsCertificationId().strip() : null,
                StringUtils.hasText(command.justification()) ? command.justification().strip() : "");
    }
}
