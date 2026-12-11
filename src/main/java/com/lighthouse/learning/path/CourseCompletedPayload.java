package com.lighthouse.learning.path;

import java.time.LocalDate;
import java.util.UUID;

record CourseCompletedPayload(UUID personId, String emailKey, String courseId, LocalDate completedOn, String activityId) {

    boolean isComplete() {
        return personId != null && courseId != null && !courseId.isBlank() && completedOn != null && activityId != null
                && !activityId.isBlank();
    }
}
