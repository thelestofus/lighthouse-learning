package com.lighthouse.learning.assignment;

import com.lighthouse.learning.catalog.CourseService;
import com.lighthouse.learning.catalog.CourseView;
import com.lighthouse.learning.people.Person;
import com.lighthouse.learning.platform.audit.AuditService;
import com.lighthouse.learning.platform.logging.OperationLog;
import com.lighthouse.learning.platform.security.AuthenticatedUser;
import com.lighthouse.learning.platform.web.ApiException;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Slf4j
public class AssignmentService {

    private final AssignmentRepository assignments;
    private final AssignmentWorkflow workflow;
    private final AssignmentScope scope;
    private final AssignmentViewAssembler assembler;
    private final CourseService courses;
    private final AuditService audit;
    private final Clock clock;

    @Transactional
    public BulkAssignmentResult assign(AuthenticatedUser user, Person assigner, BulkAssignmentCommand command) {
        OperationLog operation = OperationLog.start(log, "assignment.assign");
        if (command.type() == AssignmentType.VOLUNTARY) {
            throw ApiException.badRequest("A voluntary enrolment cannot be assigned to other people.");
        }
        LocalDate today = LocalDate.now(clock);
        LocalDate targetDate = requireTargetDate(command, today);
        CourseView course = courses.requireActive(command.courseId());
        List<UUID> personIds = command.personIds().stream().distinct().toList();
        scope.requireAssignable(user.role(), assigner, personIds);
        Set<UUID> alreadyAssigned = assignments
                .findByPersonIdInAndCourseIdAndType(personIds, course.id(), command.type()).stream()
                .map(Assignment::getPersonId).collect(Collectors.toSet());
        List<Assignment> created = personIds.stream().filter(personId -> !alreadyAssigned.contains(personId))
                .map(personId -> new NewAssignment(AssignmentIds.next(), personId, course.id(), command.type(),
                        assigner.personId(), today, targetDate))
                .map(newAssignment -> workflow.create(newAssignment, true))
                .toList();
        audit.record(user, "assignment.assign", "course", course.id(), "success",
                Map.of("type", command.type().name(), "created", String.valueOf(created.size()),
                        "skipped", String.valueOf(alreadyAssigned.size())));
        operation.success(Map.of("courseId", course.id(), "count", created.size()));
        return new BulkAssignmentResult(assembler.assemble(created), personIds.stream().filter(alreadyAssigned::contains).toList());
    }

    @Transactional
    public List<AssignmentView> accept(AuthenticatedUser user, Person person, List<String> assignmentIds) {
        OperationLog operation = OperationLog.start(log, "assignment.accept");
        List<String> distinctIds = assignmentIds.stream().distinct().toList();
        List<Assignment> owned = assignments.findByAssignmentIdInAndPersonId(distinctIds, person.personId());
        if (owned.size() != distinctIds.size()) {
            throw ApiException.notFound("Assignment not found.");
        }
        if (!owned.stream().allMatch(Assignment::isAcceptable)) {
            throw ApiException.conflict("not-acceptable", "Only open recommendations can be accepted.");
        }
        owned.stream().filter(assignment -> !assignment.isAccepted()).forEach(workflow::accept);
        audit.record(user, "assignment.accept", "assignment", String.join(",", distinctIds), "success",
                Map.of("count", String.valueOf(owned.size())));
        operation.success(Map.of("count", owned.size()));
        return assembler.assemble(owned);
    }

    private static LocalDate requireTargetDate(BulkAssignmentCommand command, LocalDate today) {
        if (command.type() == AssignmentType.RECOMMENDED) {
            return null;
        }
        if (command.targetDate() == null || command.targetDate().isBefore(today)) {
            throw ApiException.badRequest("A mandatory assignment requires a target date that is not in the past.");
        }
        return command.targetDate();
    }
}
