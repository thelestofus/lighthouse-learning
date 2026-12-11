package com.lighthouse.learning.platform.messaging;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

@Component
@RequiredArgsConstructor
@Slf4j
public class OutboxPurger {

    static final Duration RETENTION = Duration.ofDays(7);
    private static final int BATCH_SIZE = 500;

    private final OutboxEventRepository outbox;
    private final TransactionTemplate transactions;
    private final Clock clock;

    @Scheduled(fixedDelayString = "PT1H", initialDelayString = "PT1M")
    public void purgeSent() {
        Instant started = clock.instant();
        Instant cutoff = started.minus(RETENTION);
        int purged = 0;
        int batch;
        do {
            batch = purgeBatch(cutoff);
            purged += batch;
        } while (batch == BATCH_SIZE);
        log.atInfo()
                .addKeyValue("operation", "outbox.purge")
                .addKeyValue("outcome", "success")
                .addKeyValue("count", purged)
                .addKeyValue("durationMs", Duration.between(started, clock.instant()).toMillis())
                .log("outbox.purge");
    }

    private int purgeBatch(Instant cutoff) {
        Integer purged = transactions.execute(status -> {
            List<UUID> ids = outbox.findSentBefore(cutoff, PageRequest.of(0, BATCH_SIZE));
            outbox.deleteAllByIdInBatch(ids);
            return ids.size();
        });
        return purged == null ? 0 : purged;
    }
}
