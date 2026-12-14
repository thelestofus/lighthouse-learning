package com.lighthouse.learning.reminder;

public record OverdueReminderResult(int sent, int alreadyNotified, int batches) {
}
