package com.lighthouse.learning.request;

import com.lighthouse.learning.people.Person;
import com.lighthouse.learning.platform.audit.AuditService;
import com.lighthouse.learning.platform.idempotency.IdempotencyService;
import com.lighthouse.learning.platform.logging.OperationLog;
import com.lighthouse.learning.platform.security.AuthenticatedUser;
import com.lighthouse.learning.platform.web.ApiException;
import java.time.Clock;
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
class DecisionRecorder {

    private final TrainingRequestRepository requests;
    private final DecisionScope scope;
    private final RequestWorkflow workflow;
    private final RequestViewAssembler assembler;
    private final IdempotencyService idempotency;
    private final AuditService audit;
    private final Clock clock;

    @Transactional
    RequestView decide(AuthenticatedUser user, Person decider, String requestId, DecisionCommand command,
            String idempotencyKey) {
        OperationLog operation = OperationLog.start(log, "request.decide");
        Optional<RequestView> replay = idempotency.replay(user.subject(), idempotencyKey, requestId, RequestView.class);
        if (replay.isPresent()) {
            operation.write("replayed", Map.of("requestId", requestId));
            return replay.get();
        }
        TrainingRequest request = requests.findById(requestId).orElseThrow(DecisionScope::requestNotFound);
        requireNotOwn(operation, request, decider);
        RequestStage actingStage = scope.requireStageFor(user.role(), decider, request);
        requireCurrent(request, actingStage, command);
        workflow.decide(request, new DecisionInput(command.decision(), decider.personId(), command.comment(), clock.instant(), null), true);
        RequestView view = assembler.assemble(request);
        idempotency.remember(user.subject(), idempotencyKey, requestId, view);
        audit.record(user, "request.decide", "request", requestId, "success",
                Map.of("decision", command.decision().name(), "stage", actingStage.name()));
        logSuccessAfterCommit(operation, request, actingStage);
        return view;
    }

    private void requireNotOwn(OperationLog operation, TrainingRequest request, Person decider) {
        if (request.getRequesterPersonId().equals(decider.personId())) {
            operation.write("denied", Map.of("requestId", request.getRequestId(), "reason", "own_request"));
            throw DecisionScope.requestNotFound();
        }
    }

    private void requireCurrent(TrainingRequest request, RequestStage actingStage, DecisionCommand command) {
        if (request.isPending() && actingStage.isAfter(request.getStage())) {
            throw ApiException.conflict("stage-not-reached", "The request has not reached this approval stage.");
        }
        boolean unchanged = request.getStage() == command.expectedStage()
                && Objects.equals(request.getVersion(), command.expectedVersion())
                && request.getStage() == actingStage;
        if (!unchanged) {
            throw stateChanged(assembler.assemble(request));
        }
    }

    static ApiException stateChanged(RequestView current) {
        return ApiException.conflict("state-changed", "The request changed since it was displayed.")
                .withProperty("request", current);
    }

    private static void logSuccessAfterCommit(OperationLog operation, TrainingRequest request, RequestStage actingStage) {
        Map<String, Object> fields = Map.of("requestId", request.getRequestId(), "stage", actingStage.name(),
                "state", request.getState().name());
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                operation.success(fields);
            }
        });
    }
}
