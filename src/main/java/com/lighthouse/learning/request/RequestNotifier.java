package com.lighthouse.learning.request;

import com.lighthouse.learning.notification.NotificationService;
import com.lighthouse.learning.people.PeopleDirectory;
import com.lighthouse.learning.people.Person;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
class RequestNotifier {

    static final String APPROVAL_PENDING = "APPROVAL_PENDING";
    static final String REQUEST_APPROVED = "REQUEST_APPROVED";
    static final String REQUEST_REJECTED = "REQUEST_REJECTED";
    static final String REQUEST_IMPLEMENTED = "REQUEST_IMPLEMENTED";

    private final NotificationService notifications;
    private final PeopleDirectory directory;
    private final ApproverService approvers;

    void opened(TrainingRequest request, UUID sourceEventId) {
        notifyPendingApprovers(request, sourceEventId);
    }

    void decided(TrainingRequest request, UUID sourceEventId) {
        switch (request.getState()) {
            case PENDING -> notifyPendingApprovers(request, sourceEventId);
            case APPROVED -> notifyRequester(request, REQUEST_APPROVED, sourceEventId);
            case REJECTED -> notifyRequester(request, REQUEST_REJECTED, sourceEventId);
        }
    }

    void implemented(TrainingRequest request, UUID sourceEventId) {
        notifyRequester(request, REQUEST_IMPLEMENTED, sourceEventId);
    }

    private void notifyPendingApprovers(TrainingRequest request, UUID sourceEventId) {
        Map<String, String> params = params(request);
        approversAt(request).forEach(personId -> notifications.notify(personId, APPROVAL_PENDING, params, sourceEventId));
    }

    private void notifyRequester(TrainingRequest request, String type, UUID sourceEventId) {
        notifications.notify(request.getRequesterPersonId(), type, params(request), sourceEventId);
    }

    private List<UUID> approversAt(TrainingRequest request) {
        if (request.getStage() == RequestStage.MANAGER) {
            return directory.managerOf(request.getRequesterPersonId()).map(Person::personId).stream().toList();
        }
        return approvers.approversOf(request.getStage());
    }

    private static Map<String, String> params(TrainingRequest request) {
        return Map.of("requestId", request.getRequestId(), "courseId", request.getCourseId(),
                "state", request.getState().name());
    }
}
