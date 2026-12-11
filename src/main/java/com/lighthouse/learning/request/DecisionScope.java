package com.lighthouse.learning.request;

import com.lighthouse.learning.people.PeopleDirectory;
import com.lighthouse.learning.people.Person;
import com.lighthouse.learning.platform.security.LighthouseRole;
import com.lighthouse.learning.platform.web.ApiException;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
class DecisionScope {

    private final PeopleDirectory directory;
    private final ApproverService approvers;

    RequestStage requireStageFor(LighthouseRole role, Person decider, TrainingRequest request) {
        RequestStage stage = RequestStage.forRole(role).orElseThrow(() -> new AccessDeniedException("No approval stage for the role"));
        switch (stage) {
            case MANAGER -> requireDirectManager(decider, request);
            case TRAINING -> requireApprover(stage, decider);
            case FINANCE -> {
                requirePaid(request);
                requireApprover(stage, decider);
            }
        }
        return stage;
    }

    private void requireDirectManager(Person decider, TrainingRequest request) {
        if (!directory.isDirectReport(decider.personId(), request.getRequesterPersonId())) {
            throw requestNotFound();
        }
    }

    private void requireApprover(RequestStage stage, Person decider) {
        if (!approvers.isApprover(stage, decider.personId())) {
            throw requestNotFound();
        }
    }

    private void requirePaid(TrainingRequest request) {
        if (!request.isPaid()) {
            throw requestNotFound();
        }
    }

    static ApiException requestNotFound() {
        return ApiException.notFound("Request not found.");
    }
}
