package com.lighthouse.learning.assignment;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

public record AssignmentView(String id, UUID personId, String person, String courseId, String course, String provider,
        BigDecimal durationHours, AssignmentType type, UUID assignedByPersonId, String assignedBy, LocalDate assignedDate,
        LocalDate targetDate, AssignmentState state, long version) {
}
