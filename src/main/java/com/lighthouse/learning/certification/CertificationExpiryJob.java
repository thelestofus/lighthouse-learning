package com.lighthouse.learning.certification;

import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class CertificationExpiryJob {

    private final CertificationExpiryService expiry;

    @Scheduled(fixedDelayString = "PT1H", initialDelayString = "PT1M")
    public void expireDue() {
        int expired;
        do {
            expired = expiry.expireBatch();
        } while (expired == CertificationExpiryService.BATCH_SIZE);
    }
}
