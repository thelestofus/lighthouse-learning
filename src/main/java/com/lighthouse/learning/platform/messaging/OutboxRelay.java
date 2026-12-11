package com.lighthouse.learning.platform.messaging;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.event.Level;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

@Component
@RequiredArgsConstructor
@Slf4j
public class OutboxRelay {

    private static final int BATCH_SIZE = 50;

    private final OutboxEventRepository outbox;
    private final OutboxMessageSender sender;
    private final TransactionTemplate transactions;
    private final Clock clock;

    @Scheduled(fixedDelay = 1000)
    public void relayDue() {
        for (int sent = 0; sent < BATCH_SIZE; sent++) {
            if (relayNext() != Dispatch.SENT) {
                return;
            }
        }
    }

    private Dispatch relayNext() {
        Dispatch result = transactions.execute(status -> outbox.lockDue(clock.instant(), OutboxEvent.MAX_ATTEMPTS, PageRequest.of(0, 1))
                .stream()
                .findFirst()
                .map(this::relay)
                .orElse(Dispatch.NONE_DUE));
        return result == null ? Dispatch.NONE_DUE : result;
    }

    private Dispatch relay(OutboxEvent event) {
        Instant started = clock.instant();
        try {
            sender.sendAndAwaitConfirm(event);
            event.markSent(clock.instant());
            log(event, "success", started, null);
            return Dispatch.SENT;
        } catch (RuntimeException exception) {
            event.recordFailure(clock.instant(), exception.getClass().getName());
            log(event, event.isExhausted() ? "failed" : "retry", started, exception);
            return Dispatch.FAILED;
        }
    }

    private void log(OutboxEvent event, String outcome, Instant started, RuntimeException failure) {
        log.atLevel(levelOf(outcome))
                .addKeyValue("operation", "outbox.publish")
                .addKeyValue("outcome", outcome)
                .addKeyValue("eventId", event.getId())
                .addKeyValue("eventType", event.getEventType())
                .addKeyValue("exchange", MessagingNames.EVENTS_EXCHANGE)
                .addKeyValue("routingKey", event.getEventType())
                .addKeyValue("attempt", event.getAttempts() + (failure == null ? 1 : 0))
                .addKeyValue("durationMs", Duration.between(started, clock.instant()).toMillis())
                .addKeyValue("errorClass", failure == null ? null : failure.getClass().getName())
                .log("outbox.publish");
    }

    private static Level levelOf(String outcome) {
        return switch (outcome) {
            case "failed" -> Level.ERROR;
            case "retry" -> Level.WARN;
            default -> Level.INFO;
        };
    }

    private enum Dispatch {
        SENT,
        FAILED,
        NONE_DUE
    }
}
