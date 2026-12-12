package com.lighthouse.learning.catalog;

import com.lighthouse.learning.platform.audit.AuditService;
import com.lighthouse.learning.platform.logging.OperationLog;
import com.lighthouse.learning.platform.messaging.EventPublisher;
import com.lighthouse.learning.platform.security.AuthenticatedUser;
import com.lighthouse.learning.platform.web.ApiException;
import com.lighthouse.learning.platform.web.PageView;
import java.util.Collection;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Slf4j
public class CourseService {

    static final String CHANGED = "learning.course.changed";

    private final CourseRepository courses;
    private final AuditService audit;
    private final EventPublisher events;

    @Transactional(readOnly = true)
    public PageView<CourseView> list(String query, String provider, Boolean active, int page, int size) {
        PageRequest pageable = PageRequest.of(page, size, Sort.by("title", "courseId"));
        Page<Course> found = courses.search(escapeLike(normalize(query)), normalize(provider), active, pageable);
        return PageView.of(found, found.map(Course::toView).getContent());
    }

    @Transactional(readOnly = true)
    public CourseView get(String courseId) {
        return find(courseId).orElseThrow(() -> ApiException.notFound("Course not found."));
    }

    @Transactional(readOnly = true)
    public Optional<CourseView> find(String courseId) {
        return courses.findById(courseId).map(Course::toView);
    }

    @Transactional(readOnly = true)
    public CourseView requireActive(String courseId) {
        return find(courseId).filter(CourseView::active)
                .orElseThrow(() -> ApiException.conflict("course-not-available", "The course does not exist or is not active."));
    }

    @Transactional(readOnly = true)
    public Map<String, CourseView> findAll(Collection<String> courseIds) {
        return courses.findAllById(courseIds).stream()
                .map(Course::toView)
                .collect(Collectors.toMap(CourseView::id, Function.identity()));
    }

    @Transactional
    public CourseView create(AuthenticatedUser user, CourseCommand command) {
        OperationLog operation = OperationLog.start(log, "catalog.create");
        if (command.courseId() == null) {
            throw ApiException.badRequest("The course id is required.");
        }
        if (courses.existsById(command.courseId())) {
            throw ApiException.conflict("course-exists", "A course with this id already exists.");
        }
        Course course = courses.save(Course.create(command.courseId(), command));
        CourseView created = course.toView();
        events.publish(CHANGED, CourseEventPayload.of(course));
        finish(operation, user, "catalog.create", created.id());
        return created;
    }

    @Transactional
    public CourseView update(AuthenticatedUser user, String courseId, CourseCommand command) {
        OperationLog operation = OperationLog.start(log, "catalog.update");
        Course course = require(courseId);
        requireCurrentVersion(course, command);
        course.apply(command);
        courses.flush();
        events.publish(CHANGED, CourseEventPayload.of(course));
        finish(operation, user, "catalog.update", courseId);
        return course.toView();
    }

    @Transactional
    public CourseView deactivate(AuthenticatedUser user, String courseId) {
        OperationLog operation = OperationLog.start(log, "catalog.deactivate");
        Course course = require(courseId);
        course.deactivate();
        courses.flush();
        events.publish(CHANGED, CourseEventPayload.of(course));
        finish(operation, user, "catalog.deactivate", courseId);
        return course.toView();
    }

    private void requireCurrentVersion(Course course, CourseCommand command) {
        if (command.expectedVersion() == null) {
            throw ApiException.badRequest("The expected version is required.");
        }
        if (!command.expectedVersion().equals(course.getVersion())) {
            throw ApiException.conflict("state-changed", "The course changed since it was displayed.")
                    .withProperty("course", course.toView());
        }
    }

    private Course require(String courseId) {
        return courses.findById(courseId).orElseThrow(() -> ApiException.notFound("Course not found."));
    }

    private void finish(OperationLog operation, AuthenticatedUser user, String action, String courseId) {
        audit.record(user, action, "course", courseId, "success", Map.of());
        operation.success(Map.of("courseId", courseId));
    }

    private static String escapeLike(String value) {
        return value.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }

    private static String normalize(String value) {
        return value == null ? "" : value.strip().toLowerCase(Locale.ROOT);
    }
}
