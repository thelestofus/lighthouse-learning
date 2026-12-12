package com.lighthouse.learning.notification;

import com.lighthouse.learning.platform.audit.AuditService;
import com.lighthouse.learning.platform.security.AuthenticatedUser;
import java.time.Clock;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class NotificationSettingsService {

    static final TransitionFrequency DEFAULT_FREQUENCY = TransitionFrequency.IMMEDIATE;

    private static final String TARGET_TYPE = "NOTIFICATION_SETTINGS";
    private static final String TARGET_ID = String.valueOf(NotificationSettings.SINGLETON_ID);

    private final NotificationSettingsRepository settings;
    private final AuditService audit;
    private final Clock clock;

    @Transactional(readOnly = true)
    public NotificationSettingsView view() {
        return NotificationSettingsView.of(current());
    }

    @Transactional(readOnly = true)
    public TransitionFrequency transitionFrequency() {
        return current().getTransitionFrequency();
    }

    @Transactional
    public NotificationSettingsView update(AuthenticatedUser user, TransitionFrequency frequency) {
        return change(user, frequency, "NOTIFICATION_SETTINGS_CHANGED");
    }

    @Transactional
    public NotificationSettingsView reset(AuthenticatedUser user) {
        return change(user, DEFAULT_FREQUENCY, "NOTIFICATION_SETTINGS_RESET");
    }

    private NotificationSettingsView change(AuthenticatedUser user, TransitionFrequency frequency, String action) {
        NotificationSettings locked = settings.lockById(NotificationSettings.SINGLETON_ID).orElseThrow();
        TransitionFrequency previous = locked.getTransitionFrequency();
        locked.change(frequency, user.username(), clock.instant());
        audit.record(user, action, TARGET_TYPE, TARGET_ID, "success", Map.of("old", previous.name(), "new", frequency.name()));
        return NotificationSettingsView.of(locked);
    }

    private NotificationSettings current() {
        return settings.findById(NotificationSettings.SINGLETON_ID).orElseThrow();
    }
}
