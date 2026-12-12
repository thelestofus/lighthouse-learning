package com.lighthouse.learning.request;

import com.lighthouse.learning.catalog.CourseService;
import com.lighthouse.learning.catalog.CourseView;
import com.lighthouse.learning.people.Person;
import com.lighthouse.learning.platform.audit.AuditService;
import com.lighthouse.learning.platform.logging.OperationLog;
import com.lighthouse.learning.platform.security.AuthenticatedUser;
import java.time.Clock;
import java.time.LocalDate;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@RequiredArgsConstructor
@Slf4j
class RequestRecorder {

    private final CourseService courses;
    private final RequestWorkflow workflow;
    private final RequestViewAssembler assembler;
    private final AuditService audit;
    private final Clock clock;

    @Transactional
    RequestView record(AuthenticatedUser user, Person requester, CreateRequestCommand command) {
        OperationLog operation = OperationLog.start(log, "request.create");
        CourseView course = courses.requireActive(command.courseId());
        workflow.requireManager(requester);
        TrainingRequest request = workflow.open(new NewRequest(RequestIds.next(), requester, course.id(), null, course.costEur(),
                command.justification().strip(), LocalDate.now(clock)), true);
        audit.record(user, "request.create", "request", request.getRequestId(), "success",
                Map.of("courseId", course.id(), "paid", String.valueOf(request.isPaid())));
        operation.success(Map.of("requestId", request.getRequestId(), "courseId", course.id()));
        return assembler.assemble(request);
    }
}
