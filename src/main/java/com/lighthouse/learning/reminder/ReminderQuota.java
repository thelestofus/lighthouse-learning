package com.lighthouse.learning.reminder;

import com.lighthouse.learning.people.PeopleDirectory;
import com.lighthouse.learning.platform.web.ApiException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
class ReminderQuota {

    static final int MAX_PER_WINDOW = 5;
    static final Duration WINDOW = Duration.ofHours(1);

    private final PeopleDirectory directory;
    private final ReminderRepository reminders;
    private final Clock clock;

    void requireAvailable(UUID managerPersonId) {
        directory.lockPerson(managerPersonId);
        Instant now = clock.instant();
        Instant windowStart = now.minus(WINDOW);
        if (reminders.countByManagerPersonIdAndCreatedAtAfter(managerPersonId, windowStart) < MAX_PER_WINDOW) {
            return;
        }
        long retryAfter = reminders.findFirstByManagerPersonIdAndCreatedAtAfterOrderByCreatedAtAsc(managerPersonId, windowStart)
                .map(oldest -> Duration.between(now, oldest.getCreatedAt().plus(WINDOW)).toSeconds())
                .orElse(WINDOW.toSeconds());
        throw ApiException.tooManyRequests("At most %d reminders can be sent per hour.".formatted(MAX_PER_WINDOW), retryAfter);
    }
}
