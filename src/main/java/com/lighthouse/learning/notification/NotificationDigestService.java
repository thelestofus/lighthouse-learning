package com.lighthouse.learning.notification;

import static java.nio.charset.StandardCharsets.UTF_8;

import com.lighthouse.learning.notification.NotificationDigestItemRepository.PendingDay;
import com.lighthouse.learning.platform.logging.OperationLog;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Slf4j
public class NotificationDigestService {

    static final int BATCH_SIZE = 200;
    static final String DIGEST = "OBLIGATION_DIGEST";

    private final NotificationDigestItemRepository items;
    private final NotificationRepository notifications;
    private final NotificationService notificationService;
    private final Clock clock;

    @Transactional
    public void enqueue(UUID recipientPersonId, String type, Map<String, String> params, UUID sourceEventId) {
        if (items.existsByRecipientPersonIdAndTypeAndSourceEventId(recipientPersonId, type, sourceEventId)) {
            return;
        }
        items.save(new NotificationDigestItem(recipientPersonId, type, params, sourceEventId, clock.instant()));
    }

    @Transactional
    public int flushBatch(Instant now) {
        OperationLog operation = OperationLog.start(log, "notification.digest.flush");
        List<PendingDay> days = items.findPendingDaysBefore(now.truncatedTo(ChronoUnit.DAYS), BATCH_SIZE);
        int digests = 0;
        int late = 0;
        for (PendingDay day : days) {
            Outcome outcome = flushDay(day, now);
            digests += outcome == Outcome.DIGESTED ? 1 : 0;
            late += outcome == Outcome.LATE ? 1 : 0;
        }
        operation.success(Map.of("digests", digests, "lateDays", late, "skippedDays", days.size() - digests - late));
        return digests + late;
    }

    private Outcome flushDay(PendingDay pending, Instant now) {
        UUID recipient = pending.getRecipientPersonId();
        LocalDate day = LocalDate.parse(pending.getDay());
        if (!items.tryLockDay(recipient + "|" + day)) {
            return Outcome.SKIPPED;
        }
        List<NotificationDigestItem> group = items.lockPendingOfDay(recipient, startOf(day), startOf(day.plusDays(1)));
        if (group.isEmpty()) {
            return Outcome.SKIPPED;
        }
        UUID eventId = digestEventId(recipient, day);
        boolean late = notifications.existsByRecipientPersonIdAndTypeAndSourceEventId(recipient, DIGEST, eventId);
        if (!late) {
            notificationService.notify(recipient, DIGEST, paramsOf(day, group), eventId);
        }
        group.forEach(item -> item.markDigested(now));
        return late ? Outcome.LATE : Outcome.DIGESTED;
    }

    private static Map<String, String> paramsOf(LocalDate day, List<NotificationDigestItem> group) {
        return Map.of(
                "day", day.toString(),
                "atRisk", String.valueOf(countOf(group, ObligationTransitionedHandler.AT_RISK)),
                "overdue", String.valueOf(countOf(group, ObligationTransitionedHandler.OVERDUE)));
    }

    private static long countOf(List<NotificationDigestItem> group, String type) {
        return group.stream().filter(item -> type.equals(item.getType())).count();
    }

    private static Instant startOf(LocalDate day) {
        return day.atStartOfDay().toInstant(ZoneOffset.UTC);
    }

    private static UUID digestEventId(UUID recipient, LocalDate day) {
        return UUID.nameUUIDFromBytes(("digest|" + recipient + "|" + day).getBytes(UTF_8));
    }

    private enum Outcome {
        DIGESTED,
        LATE,
        SKIPPED
    }
}
