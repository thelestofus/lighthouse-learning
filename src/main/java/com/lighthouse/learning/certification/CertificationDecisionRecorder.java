package com.lighthouse.learning.certification;

import com.lighthouse.learning.people.Person;
import com.lighthouse.learning.platform.audit.AuditService;
import com.lighthouse.learning.platform.idempotency.IdempotencyService;
import com.lighthouse.learning.platform.logging.OperationLog;
import com.lighthouse.learning.platform.security.AuthenticatedUser;
import com.lighthouse.learning.platform.web.ApiException;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

@Component
@RequiredArgsConstructor
@Slf4j
class CertificationDecisionRecorder {

    private final CertificationRepository certifications;
    private final CertificationWorkflow workflow;
    private final CertificationViewAssembler assembler;
    private final IdempotencyService idempotency;
    private final AuditService audit;

    @Transactional
    CertificationView decide(AuthenticatedUser user, Person decider, String certificationId,
            CertificationDecisionCommand command, String idempotencyKey) {
        OperationLog operation = OperationLog.start(log, "certification.decide");
        Optional<CertificationView> replay = idempotency.replay(user.subject(), idempotencyKey, certificationId,
                CertificationView.class);
        if (replay.isPresent()) {
            operation.write("replayed", Map.of("certificationId", certificationId));
            return replay.get();
        }
        Certification certification = certifications.findById(certificationId).orElseThrow(CertificationAccess::notFound);
        requireNotOwn(operation, certification, decider);
        requireCurrent(certification, command);
        apply(certification, decider, command);
        CertificationView view = assembler.assemble(certification);
        idempotency.remember(user.subject(), idempotencyKey, certificationId, view);
        audit.record(user, "certification.decide", "certification", certificationId, "success",
                Map.of("decision", command.decision().name()));
        logSuccessAfterCommit(operation, certification);
        return view;
    }

    private void apply(Certification certification, Person decider, CertificationDecisionCommand command) {
        if (command.decision() == CertificationVerdict.VALIDATE) {
            workflow.validate(certification, decider.personId(), command.comment(), true);
        } else {
            workflow.reject(certification, decider.personId(), command.comment(), true);
        }
    }

    private void requireNotOwn(OperationLog operation, Certification certification, Person decider) {
        if (certification.getPersonId().equals(decider.personId())) {
            operation.write("denied", Map.of("certificationId", certification.getCertificationId(), "reason", "own_certification"));
            throw CertificationAccess.notFound();
        }
    }

    private void requireCurrent(Certification certification, CertificationDecisionCommand command) {
        boolean unchanged = certification.isPending() && Objects.equals(certification.getVersion(), command.expectedVersion());
        if (!unchanged) {
            throw stateChanged(assembler.assemble(certification));
        }
    }

    static ApiException stateChanged(CertificationView current) {
        return ApiException.conflict("state-changed", "The certification changed since it was displayed.")
                .withProperty("certification", current);
    }

    private static void logSuccessAfterCommit(OperationLog operation, Certification certification) {
        Map<String, Object> fields = Map.of("certificationId", certification.getCertificationId(),
                "state", certification.getState().name());
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                operation.success(fields);
            }
        });
    }
}
