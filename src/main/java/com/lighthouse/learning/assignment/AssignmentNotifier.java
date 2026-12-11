package com.lighthouse.learning.assignment;

import com.lighthouse.learning.notification.NotificationService;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
class AssignmentNotifier {

    static final String MANDATORY_ASSIGNED = "MANDATORY_ASSIGNED";
    static final String RECOMMENDATION_RECEIVED = "RECOMMENDATION_RECEIVED";

    private final NotificationService notifications;

    void created(Assignment assignment, UUID sourceEventId) {
        String type = assignment.isRecommendation() ? RECOMMENDATION_RECEIVED : MANDATORY_ASSIGNED;
        Map<String, String> params = new HashMap<>(Map.of("assignmentId", assignment.getAssignmentId(),
                "courseId", assignment.getCourseId()));
        if (assignment.getTargetDate() != null) {
            params.put("targetDate", assignment.getTargetDate().toString());
        }
        notifications.notify(assignment.getPersonId(), type, params, sourceEventId);
    }
}
