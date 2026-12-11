package com.lighthouse.learning.reminder;

import java.util.List;
import java.util.UUID;

public record ReminderRecipientView(UUID personId, List<String> courseIds) {
}
