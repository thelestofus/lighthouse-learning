package com.lighthouse.learning.request;

import com.lighthouse.learning.people.PeopleDirectory;
import com.lighthouse.learning.people.Person;
import com.lighthouse.learning.platform.messaging.EventPublisher;
import com.lighthouse.learning.platform.web.ApiException;
import java.time.Clock;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
class RequestWorkflow {

    static final String REQUEST_CHANGED = "learning.request.changed";

    private final TrainingRequestRepository requests;
    private final ApprovalDecisionRepository decisions;
    private final EventPublisher events;
    private final RequestNotifier notifier;
    private final PeopleDirectory directory;
    private final Clock clock;

    void requireManager(Person requester) {
        if (directory.managerOf(requester.personId()).isEmpty()) {
            throw ApiException.conflict("no-manager", "The requester has no active direct manager to approve the request.");
        }
    }

    @Transactional(propagation = Propagation.MANDATORY)
    TrainingRequest open(NewRequest newRequest, boolean notify) {
        TrainingRequest request = requests.saveAndFlush(TrainingRequest.open(newRequest, clock.instant()));
        UUID eventId = events.publish(REQUEST_CHANGED, RequestChangedPayload.of(request));
        if (notify) {
            notifier.opened(request, eventId);
        }
        return request;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    void decide(TrainingRequest request, DecisionInput input, boolean notify) {
        RequestStage stage = request.getStage();
        int sequence = decisions.countByRequestId(request.getRequestId()) + 1;
        decisions.save(new ApprovalDecision(request.getRequestId(), sequence, stage, input));
        if (input.kind() == DecisionKind.APPROVE) {
            request.approve(clock.instant());
        } else {
            request.reject(clock.instant());
        }
        requests.saveAndFlush(request);
        UUID eventId = events.publish(REQUEST_CHANGED, RequestChangedPayload.of(request));
        if (notify) {
            notifier.decided(request, eventId);
        }
    }

    @Transactional(propagation = Propagation.MANDATORY)
    void implement(TrainingRequest request, boolean notify) {
        request.implement(clock.instant());
        requests.saveAndFlush(request);
        UUID eventId = events.publish(REQUEST_CHANGED, RequestChangedPayload.of(request));
        if (notify) {
            notifier.implemented(request, eventId);
        }
    }
}
