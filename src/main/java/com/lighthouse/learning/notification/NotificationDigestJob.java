package com.lighthouse.learning.notification;

import java.time.Clock;
import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class NotificationDigestJob {

    private final NotificationDigestService digests;
    private final Clock clock;

    @Scheduled(fixedDelayString = "PT15M", initialDelayString = "PT1M")
    public void flushDue() {
        int flushed;
        do {
            flushed = digests.flushBatch(clock.instant());
        } while (flushed == NotificationDigestService.BATCH_SIZE);
    }
}
