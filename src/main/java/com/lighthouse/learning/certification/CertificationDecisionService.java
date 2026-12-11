package com.lighthouse.learning.certification;

import com.lighthouse.learning.people.Person;
import com.lighthouse.learning.platform.security.AuthenticatedUser;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class CertificationDecisionService {

    private final CertificationDecisionRecorder recorder;
    private final CertificationQueryService queries;

    public CertificationView decide(AuthenticatedUser user, Person decider, String certificationId,
            CertificationDecisionCommand command, String idempotencyKey) {
        try {
            return recorder.decide(user, decider, certificationId, command, idempotencyKey);
        } catch (DataIntegrityViolationException | OptimisticLockingFailureException exception) {
            throw CertificationDecisionRecorder.stateChanged(queries.current(certificationId));
        }
    }
}
