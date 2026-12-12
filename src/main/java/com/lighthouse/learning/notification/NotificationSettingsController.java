package com.lighthouse.learning.notification;

import com.lighthouse.learning.platform.security.CurrentUser;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/learning/notification-settings")
public class NotificationSettingsController {

    private final NotificationSettingsService settings;
    private final CurrentUser currentUser;

    @GetMapping
    @PreAuthorize("hasRole('TRAINING')")
    NotificationSettingsView get() {
        return settings.view();
    }

    @PutMapping
    @PreAuthorize("hasRole('TRAINING')")
    NotificationSettingsView update(@Valid @RequestBody NotificationSettingsCommand command) {
        return settings.update(currentUser.require(), command.transitionFrequency());
    }

    @PostMapping("/reset")
    @PreAuthorize("hasRole('TRAINING')")
    NotificationSettingsView reset() {
        return settings.reset(currentUser.require());
    }
}
