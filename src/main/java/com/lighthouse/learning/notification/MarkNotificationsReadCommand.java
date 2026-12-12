package com.lighthouse.learning.notification;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;

public record MarkNotificationsReadCommand(@Size(min = 1, max = 100) List<@NotNull UUID> notificationIds) {
}
