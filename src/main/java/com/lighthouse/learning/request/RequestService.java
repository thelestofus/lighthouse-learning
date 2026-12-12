package com.lighthouse.learning.request;

import com.lighthouse.learning.assignment.MandatoryCoursePolicy;
import com.lighthouse.learning.catalog.CourseService;
import com.lighthouse.learning.people.Person;
import com.lighthouse.learning.platform.security.AuthenticatedUser;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class RequestService {

    private final CourseService courses;
    private final MandatoryCoursePolicy mandatory;
    private final RequestRecorder recorder;

    public RequestView create(AuthenticatedUser user, Person requester, String userToken, CreateRequestCommand command) {
        courses.requireActive(command.courseId());
        mandatory.requireNotMandatory(userToken, requester.personId(), command.courseId());
        return recorder.record(user, requester, command);
    }
}
