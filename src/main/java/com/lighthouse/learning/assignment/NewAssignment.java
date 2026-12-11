package com.lighthouse.learning.assignment;

import java.time.LocalDate;
import java.util.UUID;

record NewAssignment(String assignmentId, UUID personId, String courseId, AssignmentType type, UUID assignedByPersonId,
        LocalDate assignedDate, LocalDate targetDate) {
}
