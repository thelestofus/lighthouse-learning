package com.lighthouse.learning.path;

import java.time.LocalDate;
import java.util.UUID;

public record CompletionRecord(UUID personId, String courseId, String activityId, LocalDate completedOn) {
}
