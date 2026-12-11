package com.lighthouse.learning.reminder;

import com.lighthouse.learning.people.Person;
import com.lighthouse.learning.platform.security.AuthenticatedUser;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class ReminderService {

    private final ReminderRecorder recorder;
    private final ReminderScope scope;
    private final DeadlineChecker deadlines;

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
