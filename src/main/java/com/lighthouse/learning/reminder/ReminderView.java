package com.lighthouse.learning.reminder;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public record ReminderView(UUID id, LocalDate dueBy, String message, Instant createdAt, List<ReminderRecipientView> recipients) {
}
