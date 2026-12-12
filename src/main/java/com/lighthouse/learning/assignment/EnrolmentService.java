package com.lighthouse.learning.assignment;

import com.lighthouse.learning.catalog.CourseService;
import com.lighthouse.learning.catalog.CourseView;
import com.lighthouse.learning.people.Person;
import com.lighthouse.learning.platform.security.AuthenticatedUser;
import com.lighthouse.learning.platform.web.ApiException;
import java.math.BigDecimal;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class EnrolmentService {

    private final CourseService courses;
    private final MandatoryCoursePolicy mandatory;
    private final EnrolmentRecorder recorder;

    public EnrolmentResult enrol(AuthenticatedUser user, Person person, String userToken, EnrolmentCommand command) {
        CourseView course = requireFreeCourse(command.courseId());
        Optional<AssignmentView> replay = recorder.replay(user, person, course.id());
        if (replay.isPresent()) {
            return new EnrolmentResult(replay.get(), false);
        }
        mandatory.requireNotMandatory(userToken, person.personId(), course.id());
        try {
            return new EnrolmentResult(recorder.enrol(user, person, course), true);
        } catch (DataIntegrityViolationException exception) {
            return new EnrolmentResult(recorder.replay(user, person, course.id()).orElseThrow(() -> exception), false);
        }
    }

    private CourseView requireFreeCourse(String courseId) {
        CourseView course = courses.requireActive(courseId);
        if (course.costEur().compareTo(BigDecimal.ZERO) > 0) {
            throw ApiException.conflict("course-not-free", "Only free courses can be self-enrolled.");
        }
        return course;
    }
}
