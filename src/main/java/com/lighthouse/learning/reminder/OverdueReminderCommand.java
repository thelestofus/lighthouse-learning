package com.lighthouse.learning.reminder;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;

public record OverdueReminderCommand(@NotNull LocalDate dueBy, @NotBlank @Size(max = 1000) String message,
        @Min(1) @Max(ReminderCommand.MAX_RECIPIENTS * ReminderQuota.MAX_PER_WINDOW) int expectedPeople) {
}
