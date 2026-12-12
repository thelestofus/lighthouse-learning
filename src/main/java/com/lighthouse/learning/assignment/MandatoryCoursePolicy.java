package com.lighthouse.learning.assignment;

import com.lighthouse.learning.compliance.ComplianceClient;
import com.lighthouse.learning.platform.web.ApiException;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class MandatoryCoursePolicy {

    private final AssignmentRepository assignments;
    private final ComplianceClient compliance;

    public void requireNotMandatory(String userToken, UUID personId, String courseId) {
        boolean assigned = assignments.existsByPersonIdAndCourseIdAndType(personId, courseId, AssignmentType.MANDATORY);
        if (assigned || compliance.ownObligationCourseIds(userToken).contains(courseId)) {
            throw ApiException.conflict("course-mandatory", "The course is already mandatory for this person.");
        }
    }
}
