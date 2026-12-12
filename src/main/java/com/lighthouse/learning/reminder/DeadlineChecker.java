package com.lighthouse.learning.reminder;

import com.lighthouse.learning.compliance.ComplianceClient;
import com.lighthouse.learning.platform.web.ApiException;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
class DeadlineChecker {

    private final ComplianceClient compliance;

    void requireUnchanged(String userToken, ReminderCommand command) {
        List<DeadlineDifference> differences = command.recipients().stream()
                .flatMap(recipient -> differencesOf(userToken, command.dueBy(), recipient))
                .toList();
        if (!differences.isEmpty()) {
            throw ApiException.conflict("state-changed", "The deadlines changed since the reminder was prepared.")
                    .withProperty("differences", differences);
        }
    }

    private Stream<DeadlineDifference> differencesOf(String userToken, LocalDate dueBy, ReminderRecipientCommand recipient) {
        List<ComplianceClient.Obligation> obligations = compliance.obligationsOf(userToken, recipient.personId());
        return recipient.courseIds().stream()
                .map(courseId -> differenceOf(recipient, courseId, currentDeadline(obligations, courseId, dueBy)))
                .flatMap(Optional::stream);
    }

    private static Optional<LocalDate> currentDeadline(List<ComplianceClient.Obligation> obligations, String courseId,
            LocalDate dueBy) {
        return obligations.stream()
                .filter(obligation -> courseId.equals(obligation.courseId()) && obligation.isOpen())
                .map(ComplianceClient.Obligation::dueDate)
                .filter(deadline -> deadline != null && !deadline.isAfter(dueBy))
                .findFirst();
    }

    private static Optional<DeadlineDifference> differenceOf(ReminderRecipientCommand recipient, String courseId,
            Optional<LocalDate> current) {
        LocalDate expected = recipient.expectedOrEmpty().get(courseId);
        LocalDate actual = current.orElse(null);
        boolean changed = actual == null || (expected != null && !expected.equals(actual));
        return changed
                ? Optional.of(new DeadlineDifference(recipient.personId(), courseId, expected, actual))
                : Optional.empty();
    }
}
