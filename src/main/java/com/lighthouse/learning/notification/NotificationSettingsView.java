package com.lighthouse.learning.notification;

import java.time.Instant;

public record NotificationSettingsView(TransitionFrequency transitionFrequency, String changedBy, Instant changedAt,
        TransitionFrequency defaultTransitionFrequency) {

    static NotificationSettingsView of(NotificationSettings settings) {
        return new NotificationSettingsView(settings.getTransitionFrequency(), settings.getChangedBy(), settings.getChangedAt(),
                NotificationSettingsService.DEFAULT_FREQUENCY);
    }
}
