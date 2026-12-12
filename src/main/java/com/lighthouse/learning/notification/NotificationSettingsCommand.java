package com.lighthouse.learning.notification;

import jakarta.validation.constraints.NotNull;

public record NotificationSettingsCommand(@NotNull TransitionFrequency transitionFrequency) {
}
