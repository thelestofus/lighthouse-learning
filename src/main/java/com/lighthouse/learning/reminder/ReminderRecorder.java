package com.lighthouse.learning.reminder;

import com.lighthouse.learning.notification.NotificationService;
import com.lighthouse.learning.people.Person;
import com.lighthouse.learning.platform.audit.AuditService;
import com.lighthouse.learning.platform.idempotency.IdempotencyService;
import com.lighthouse.learning.platform.logging.OperationLog;
import com.lighthouse.learning.platform.security.AuthenticatedUser;
import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

@Component
@RequiredArgsConstructor
@Slf4j
class ReminderRecorder {

    private static final String REMINDER = "REMINDER";
    private static final String IDEMPOTENCY_SCOPE = "reminder.send";

    private final ReminderRepository reminders;
    private final ReminderRecipientRepository recipients;
    private final ReminderViewAssembler assembler;
    private final ReminderScope scope;
    private final ReminderQuota quota;
    private final NotificationService notifications;
    private final IdempotencyService idempotency;
    private final AuditService audit;
    private final Clock clock;

    @Transactional
    Optional<ReminderView> replayOf(AuthenticatedUser user, String idempotencyKey) {
        return idempotency.replay(user.subject(), idempotencyKey, IDEMPOTENCY_SCOPE, ReminderView.class);
    }

    @Transactional
    ReminderView record(AuthenticatedUser user, Person manager, String idempotencyKey, ReminderCommand command) {
        OperationLog operation = OperationLog.start(log, "reminder.send");
        Optional<ReminderView> replay = replayOf(user, idempotencyKey);
        if (replay.isPresent()) {
            operation.write("replayed", Map.of("reminderId", replay.get().id().toString()));
            return replay.get();
        }
        quota.requireAvailable(manager.personId());
        scope.requireDirectReports(manager.personId(), command.personIds());
        Reminder reminder = reminders.save(new Reminder(manager.personId(), command.message().strip(), command.dueBy(),
                clock.instant(), idempotencyKey));
        List<ReminderRecipient> saved = recipients.saveAll(command.recipients().stream()
                .map(recipient -> new ReminderRecipient(reminder.getId(), recipient.personId(),
                        assembler.serialize(recipient.courseIds())))
                .toList());
        saved.forEach(recipient -> notify(reminder, recipient));
        ReminderView view = assembler.assemble(reminder, saved);
        idempotency.remember(user.subject(), idempotencyKey, IDEMPOTENCY_SCOPE, view);
        audit.record(user, "REMINDER_SENT", "reminder", reminder.getId().toString(), "success",
                Map.of("recipients", String.valueOf(saved.size())));
        logSuccessAfterCommit(operation, reminder, saved.size());
        return view;
    }

    private void notify(Reminder reminder, ReminderRecipient recipient) {
        notifications.notify(recipient.getPersonId(), REMINDER, Map.of(
                "reminderId", reminder.getId().toString(),
                "dueBy", reminder.getDueBy().toString(),
                "message", reminder.getMessage(),
                "courseIds", String.join(",", assembler.courseIds(recipient))), reminder.getId());
    }

    private static void logSuccessAfterCommit(OperationLog operation, Reminder reminder, int count) {
        Map<String, Object> fields = Map.of("reminderId", reminder.getId().toString(), "count", count);
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                operation.success(fields);
            }
        });
    }
}
