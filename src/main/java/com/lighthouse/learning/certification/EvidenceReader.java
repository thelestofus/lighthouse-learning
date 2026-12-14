package com.lighthouse.learning.certification;

import com.lighthouse.learning.people.Person;
import com.lighthouse.learning.platform.logging.OperationLog;
import com.lighthouse.learning.platform.security.LighthouseRole;
import com.lighthouse.learning.platform.storage.EvidenceStorage;
import com.lighthouse.learning.platform.storage.EvidenceStorageException;
import com.lighthouse.learning.platform.web.ApiException;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
@Slf4j
public class EvidenceReader {

    private final CertificationQueryService queries;
    private final EvidenceStorage storage;

    public EvidenceContent read(LighthouseRole role, Person viewer, String certificationId) {
        OperationLog operation = OperationLog.start(log, "certification.evidence.read");
        Certification certification = queries.visible(role, viewer, certificationId);
        if (!certification.hasEvidenceFile()) {
            throw CertificationAccess.notFound();
        }
        byte[] bytes = fetch(operation, certification);
        if (!EvidenceDigest.sha256(bytes).equals(certification.getEvidenceSha256())) {
            operation.write("failed", Map.of("certificationId", certificationId, "reason", "checksum_mismatch"));
            throw ApiException.badGateway("evidence-corrupted", "The stored evidence does not match its checksum.");
        }
        operation.success(Map.of("certificationId", certificationId, "sizeBytes", bytes.length));
        return new EvidenceContent(bytes, certification.getEvidenceContentType(), certification.getEvidenceFileName());
    }

    private byte[] fetch(OperationLog operation, Certification certification) {
        try {
            return storage.get(certification.getEvidenceObjectKey());
        } catch (EvidenceStorageException exception) {
            operation.write("failed", Map.of("certificationId", certification.getCertificationId(),
                    "errorClass", exception.getClass().getName()));
            if (exception instanceof EvidenceStorageException.MissingObject) {
                throw ApiException.badGateway("evidence-missing", "The registered evidence file is missing from storage.");
            }
            throw ApiException.badGateway("storage-unavailable", "The evidence could not be read. Try again later.");
        }
    }
}
