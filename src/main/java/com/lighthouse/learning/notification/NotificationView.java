package com.lighthouse.learning.notification;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

public record NotificationView(UUID id, String type, Map<String, String> params, UUID sourceEventId, Instant createdAt,
        Instant readAt) {

    static NotificationView of(Notification notification) {
        return new NotificationView(notification.getId(), notification.getType(), notification.getParams(),
                notification.getSourceEventId(), notification.getCreatedAt(), notification.getReadAt());
    }
}
