package com.lighthouse.learning.request;

import com.lighthouse.learning.catalog.CourseService;
import com.lighthouse.learning.catalog.CourseView;
import com.lighthouse.learning.people.PeopleDirectory;
import com.lighthouse.learning.people.Person;
import com.lighthouse.learning.platform.audit.AuditService;
import com.lighthouse.learning.platform.logging.OperationLog;
import com.lighthouse.learning.platform.security.AuthenticatedUser;
import com.lighthouse.learning.platform.web.ApiException;
import java.time.Clock;
import java.time.LocalDate;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Slf4j
public class RequestService {

    private final CourseService courses;
    private final PeopleDirectory directory;
    private final RequestWorkflow workflow;
    private final RequestViewAssembler assembler;
    private final AuditService audit;
    private final Clock clock;

    @Transactional
    public RequestView create(AuthenticatedUser user, Person requester, CreateRequestCommand command) {
        OperationLog operation = OperationLog.start(log, "request.create");
        CourseView course = courses.find(command.courseId()).filter(CourseView::active)
                .orElseThrow(() -> ApiException.conflict("course-not-available", "The course does not exist or is not active."));
        if (directory.managerOf(requester.personId()).isEmpty()) {
            throw ApiException.conflict("no-manager", "The requester has no active direct manager to approve the request.");
        }
        TrainingRequest request = workflow.open(new NewRequest(RequestIds.next(), requester, course.id(), course.costEur(),
                command.justification().strip(), LocalDate.now(clock)), true);
        audit.record(user, "request.create", "request", request.getRequestId(), "success",
                Map.of("courseId", course.id(), "paid", String.valueOf(request.isPaid())));
        operation.success(Map.of("requestId", request.getRequestId(), "courseId", course.id()));
        return assembler.assemble(request);
    }
}
