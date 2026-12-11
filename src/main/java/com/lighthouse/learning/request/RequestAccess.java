package com.lighthouse.learning.request;

import com.lighthouse.learning.people.PeopleDirectory;
import com.lighthouse.learning.people.Person;
import com.lighthouse.learning.platform.security.LighthouseRole;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
class RequestAccess {

    private final PeopleDirectory directory;
    private final ApprovalDecisionRepository decisions;
    private final ApproverService approvers;

    boolean canView(LighthouseRole role, Person viewer, TrainingRequest request) {
        return viewer.personId().equals(request.getRequesterPersonId())
                || (role == LighthouseRole.TRAINING && approvers.isApprover(RequestStage.TRAINING, viewer.personId()))
                || directory.isDirectReport(viewer.personId(), request.getRequesterPersonId())
                || (role == LighthouseRole.FINANCE && approvers.isApprover(RequestStage.FINANCE, viewer.personId())
                        && hasReachedFinance(request));
    }

    private boolean hasReachedFinance(TrainingRequest request) {
        return request.isPaid() && (request.getStage() == RequestStage.FINANCE || request.hasPassedFinance()
                || decisions.existsByRequestIdAndStage(request.getRequestId(), RequestStage.FINANCE));
    }
}
