package com.lighthouse.learning.request;

import com.lighthouse.learning.people.Person;
import com.lighthouse.learning.platform.security.AuthenticatedUser;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class DecisionService {

    private final DecisionRecorder recorder;
    private final RequestQueryService queries;

    public RequestView decide(AuthenticatedUser user, Person decider, String requestId, DecisionCommand command,
            String idempotencyKey) {
        try {
            return recorder.decide(user, decider, requestId, command, idempotencyKey);
        } catch (DataIntegrityViolationException | OptimisticLockingFailureException exception) {
            throw DecisionRecorder.stateChanged(queries.current(requestId));
        }
    }
}
