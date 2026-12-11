package com.lighthouse.learning.assignment;

import java.time.LocalDate;
import java.util.UUID;

record AssignmentEventPayload(String assignmentId, UUID personId, String emailKey, String courseId, AssignmentType type,
        LocalDate assignedDate, LocalDate targetDate, AssignmentState state) {

    static AssignmentEventPayload of(Assignment assignment, String emailKey) {
        return new AssignmentEventPayload(assignment.getAssignmentId(), assignment.getPersonId(), emailKey,
                assignment.getCourseId(), assignment.getType(), assignment.getAssignedDate(), assignment.getTargetDate(),
                assignment.getState());
    }
}
