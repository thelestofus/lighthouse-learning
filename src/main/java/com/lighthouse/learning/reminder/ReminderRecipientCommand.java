package com.lighthouse.learning.reminder;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public record ReminderRecipientCommand(@NotNull UUID personId, @NotEmpty @Size(max = MAX_COURSES) List<String> courseIds,
        Map<String, LocalDate> expectedDeadlines) {

    static final int MAX_COURSES = 50;

    Map<String, LocalDate> expectedOrEmpty() {
        return expectedDeadlines == null ? Map.of() : expectedDeadlines;
    }
}
