package com.lighthouse.learning.reminder;

import com.lighthouse.learning.compliance.ComplianceClient;
import com.lighthouse.learning.compliance.ComplianceClient.Obligation;
import com.lighthouse.learning.compliance.ComplianceClient.TeamMember;
import com.lighthouse.learning.people.Person;
import com.lighthouse.learning.platform.security.AuthenticatedUser;
import com.lighthouse.learning.platform.web.ApiException;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class ReminderService {

    private final ReminderRecorder recorder;
    private final ReminderScope scope;
    private final DeadlineChecker deadlines;
    private final ComplianceClient compliance;

    public OverdueReminderResult sendOverdue(AuthenticatedUser user, Person manager, String userToken, String key,
            OverdueReminderCommand command) {
        Optional<OverdueReminderResult> replay = recorder.replayOverdue(user, key);
        if (replay.isPresent()) {
            return replay.get();
        }
        List<TeamMember> team = compliance.overdueTeam(userToken);
        var ids = team.stream().map(TeamMember::id).distinct().toList();
        if (team.size() != command.expectedPeople() || ids.size() != team.size()) {
            throw ApiException.conflict("state-changed", "The overdue audience changed. Check the team before sending.");
        }
        scope.requireDirectReports(manager.personId(), ids);
        List<ReminderRecipientCommand> recipients = team.stream()
                .map(member -> overdueRecipient(userToken, command, member))
                .toList();
        return recorder.recordOverdue(user, manager, key, command, recipients);
    }

    private ReminderRecipientCommand overdueRecipient(String token, OverdueReminderCommand command, TeamMember member) {
        List<Obligation> overdue = compliance.obligationsOf(token, member.id()).stream().filter(Obligation::isOverdue).toList();
        if (overdue.size() != member.overdueCount() || overdue.stream()
                .anyMatch(item -> item.dueDate() == null || item.dueDate().isAfter(command.dueBy()))) {
            throw ApiException.conflict("state-changed", "Check the overdue courses and reminder date before sending.");
        }
        List<String> courses = overdue.stream().map(Obligation::courseId).distinct().toList();
        if (courses.size() > ReminderRecipientCommand.MAX_COURSES) {
            throw ApiException.badRequest("A recipient exceeds the course limit per reminder.");
        }
        return new ReminderRecipientCommand(member.id(), courses, Map.of());
    }

    public ReminderView send(AuthenticatedUser user, Person manager, String userToken, String idempotencyKey,
            ReminderCommand command) {
        Optional<ReminderView> replay = recorder.replayOf(user, idempotencyKey);
        if (replay.isPresent()) {
            return replay.get();
        }
        scope.requireDirectReports(manager.personId(), command.personIds());
        deadlines.requireUnchanged(userToken, command);
        return recorder.record(user, manager, idempotencyKey, command);
    }
}
