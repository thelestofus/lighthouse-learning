package com.lighthouse.learning.notification;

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
        if (notifications.existsByRecipientPersonIdAndTypeAndSourceEventId(recipientPersonId, type, sourceEventId)) {
            logWrite("notification.create", "duplicate");
            return;
        }
        notifications.save(new Notification(recipientPersonId, type, params, sourceEventId, clock.instant()));
        logWrite("notification.create", "success");
    }

    @Transactional(readOnly = true)
    public PageView<NotificationView> list(UUID recipientPersonId, boolean unreadOnly, int page, int size) {
        Pageable pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt", "id"));
        Page<Notification> found = unreadOnly
                ? notifications.findByRecipientPersonIdAndReadAtIsNull(recipientPersonId, pageable)
                : notifications.findByRecipientPersonId(recipientPersonId, pageable);
        return PageView.of(found, found.map(NotificationView::of).getContent());
    }

    @Transactional
    public NotificationView markRead(UUID recipientPersonId, UUID notificationId) {
        Notification notification = notifications.findByIdAndRecipientPersonId(notificationId, recipientPersonId)
                .orElseThrow(() -> ApiException.notFound("Notification not found."));
        notification.markRead(clock.instant());
        logWrite("notification.read", "success");
        return NotificationView.of(notification);
    }

    private void logWrite(String operation, String outcome) {
        log.atInfo()
                .addKeyValue("operation", operation)
                .addKeyValue("outcome", outcome)
                .log(operation);
    }
}
