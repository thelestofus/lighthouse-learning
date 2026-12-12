package com.lighthouse.learning.assignment;

import com.lighthouse.learning.catalog.CourseView;
import com.lighthouse.learning.people.Person;
import com.lighthouse.learning.platform.audit.AuditService;
import com.lighthouse.learning.platform.logging.OperationLog;
import com.lighthouse.learning.platform.security.AuthenticatedUser;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@RequiredArgsConstructor
@Slf4j
class EnrolmentRecorder {

    private final AssignmentRepository assignments;
    private final AssignmentWorkflow workflow;
    private final AssignmentViewAssembler assembler;
    private final AuditService audit;
    private final Clock clock;

    @Transactional
    Optional<AssignmentView> replay(AuthenticatedUser user, Person person, String courseId) {
        OperationLog operation = OperationLog.start(log, "assignment.enrol");
        return assignments.findByPersonIdAndCourseIdAndType(person.personId(), courseId, AssignmentType.VOLUNTARY)
                .map(assignment -> replayed(operation, user, assignment));
    }

    @Transactional
    AssignmentView enrol(AuthenticatedUser user, Person person, CourseView course) {
        OperationLog operation = OperationLog.start(log, "assignment.enrol");
        NewAssignment enrolment = new NewAssignment(AssignmentIds.next(), person.personId(), course.id(),
                AssignmentType.VOLUNTARY, person.personId(), LocalDate.now(clock), null);
        Assignment assignment = workflow.create(enrolment, false);
        audit.record(user, "assignment.enrol", "assignment", assignment.getAssignmentId(), "success",
                Map.of("courseId", course.id()));
        operation.success(Map.of("assignmentId", assignment.getAssignmentId(), "courseId", course.id()));
        return viewOf(assignment);
    }

    private AssignmentView replayed(OperationLog operation, AuthenticatedUser user, Assignment assignment) {
        audit.record(user, "assignment.enrol", "assignment", assignment.getAssignmentId(), "replayed",
                Map.of("courseId", assignment.getCourseId()));
        operation.write("replayed", Map.of("assignmentId", assignment.getAssignmentId(), "courseId", assignment.getCourseId()));
        return viewOf(assignment);
    }

    private AssignmentView viewOf(Assignment assignment) {
        return assembler.assemble(List.of(assignment)).get(0);
    }
}
