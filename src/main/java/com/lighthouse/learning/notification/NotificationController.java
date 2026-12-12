package com.lighthouse.learning.notification;

import com.lighthouse.learning.people.CurrentPerson;
import com.lighthouse.learning.platform.security.CurrentUser;
import com.lighthouse.learning.platform.web.PageView;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/learning/notifications")
@PreAuthorize("hasAnyRole('EMPLOYEE', 'MANAGER', 'TRAINING', 'FINANCE')")
public class NotificationController {

    private final NotificationService notifications;
    private final CurrentPerson currentPerson;
    private final CurrentUser currentUser;

    @GetMapping
    PageView<NotificationView> list(@RequestParam(defaultValue = "false") boolean unreadOnly,
            @RequestParam(defaultValue = "0") @Min(0) int page, @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return notifications.list(currentPerson.require().personId(), currentUser.require().role(), unreadOnly, page, size);
    }

    @PostMapping("/read")
    NotificationsReadView markAllRead(@Valid @RequestBody MarkNotificationsReadCommand command) {
        return notifications.markAllRead(currentPerson.require().personId(), currentUser.require().role(), command);
    }

    @PostMapping("/{id}/read")
    NotificationView markRead(@PathVariable UUID id) {
        return notifications.markRead(currentPerson.require().personId(), currentUser.require().role(), id);
    }
}
