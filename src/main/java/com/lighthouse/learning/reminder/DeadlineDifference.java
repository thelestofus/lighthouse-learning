package com.lighthouse.learning.reminder;

import java.time.LocalDate;
import java.util.UUID;

public record DeadlineDifference(UUID personId, String courseId, LocalDate expectedDeadline, LocalDate currentDeadline) {
}
