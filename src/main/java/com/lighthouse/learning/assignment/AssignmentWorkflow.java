package com.lighthouse.learning.assignment;

import com.lighthouse.learning.people.PeopleDirectory;
import com.lighthouse.learning.platform.messaging.EventPublisher;
import java.time.Clock;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
class AssignmentWorkflow {

    static final String CREATED = "learning.assignment.created";
    static final String UPDATED = "learning.assignment.updated";

    private final AssignmentRepository assignments;
    private final EventPublisher events;
    private final AssignmentNotifier notifier;
    private final PeopleDirectory directory;
    private final Clock clock;

    @Transactional(propagation = Propagation.MANDATORY)
    Assignment create(NewAssignment newAssignment, boolean notify) {
        Assignment assignment = assignments.saveAndFlush(Assignment.create(newAssignment, clock.instant()));
        UUID eventId = events.publish(CREATED, AssignmentEventPayload.of(assignment, emailKeyOf(assignment)));
        if (notify) {
            notifier.created(assignment, eventId);
        }
        return assignment;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    void accept(Assignment assignment) {
        assignment.accept();
        assignments.saveAndFlush(assignment);
        events.publish(UPDATED, AssignmentEventPayload.of(assignment, emailKeyOf(assignment)));
    }

    private String emailKeyOf(Assignment assignment) {
        return directory.emailKeyOf(assignment.getPersonId()).orElse(null);
    }
}
