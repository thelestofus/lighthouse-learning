package com.lighthouse.learning.notification;

import com.lighthouse.learning.platform.security.LighthouseRole;
import com.lighthouse.learning.platform.web.ApiException;
import com.lighthouse.learning.platform.web.PageView;
import java.time.Clock;
import java.util.Map;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Slf4j
public class NotificationService {

    private final NotificationRepository notifications;
    private final Clock clock;

    @Transactional
    public void notify(UUID recipientPersonId, String type, Map<String, String> params, UUID sourceEventId) {
        notify(recipientPersonId, null, type, params, sourceEventId);
    }

    @Transactional
    public void notify(UUID recipientPersonId, LighthouseRole recipientRole, String type, Map<String, String> params,
            UUID sourceEventId) {
        String role = recipientRole == null ? null : recipientRole.name();
        if (isDuplicate(recipientPersonId, role, type, sourceEventId)) {
            logWrite("notification.create", "duplicate");
            return;
        }
        notifications.save(new Notification(recipientPersonId, role, type, params, sourceEventId, clock.instant()));
        logWrite("notification.create", "success");
    }

    private boolean isDuplicate(UUID recipientPersonId, String role, String type, UUID sourceEventId) {
        return notifications.existsByRecipientPersonIdAndRecipientRoleAndTypeAndSourceEventId(recipientPersonId, role, type,
                sourceEventId)
                || notifications.existsByRecipientPersonIdAndRecipientRoleIsNullAndTypeAndSourceEventId(recipientPersonId, type,
                        sourceEventId);
    }

    @Transactional(readOnly = true)
    public PageView<NotificationView> list(UUID recipientPersonId, LighthouseRole role, boolean unreadOnly, int page, int size) {
        Pageable pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt", "id"));
        Page<Notification> found = unreadOnly
                ? notifications.findVisibleUnread(recipientPersonId, role.name(), pageable)
                : notifications.findVisible(recipientPersonId, role.name(), pageable);
        return PageView.of(found, found.map(NotificationView::of).getContent());
    }

    @Transactional
    public NotificationView markRead(UUID recipientPersonId, LighthouseRole role, UUID notificationId) {
        Notification notification = notifications.findVisibleById(notificationId, recipientPersonId, role.name())
                .orElseThrow(() -> ApiException.notFound("Notification not found."));
        notification.markRead(clock.instant());
        logWrite("notification.read", "success");
        return NotificationView.of(notification);
    }

    @Transactional
    public NotificationsReadView markAllRead(UUID recipientPersonId, LighthouseRole role, MarkNotificationsReadCommand command) {
        int marked = command.notificationIds() == null
                ? notifications.markVisibleUnreadRead(recipientPersonId, role.name(), clock.instant())
                : notifications.markListedRead(recipientPersonId, role.name(), command.notificationIds(), clock.instant());
        logWrite("notification.read-all", "success");
        return new NotificationsReadView(marked);
    }

    private void logWrite(String operation, String outcome) {
        log.atInfo()
                .addKeyValue("operation", operation)
                .addKeyValue("outcome", outcome)
                .log(operation);
    }
}
