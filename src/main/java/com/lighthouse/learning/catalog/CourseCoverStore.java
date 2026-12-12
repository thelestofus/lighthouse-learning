package com.lighthouse.learning.catalog;

import com.lighthouse.learning.platform.audit.AuditService;
import com.lighthouse.learning.platform.security.AuthenticatedUser;
import com.lighthouse.learning.platform.web.ApiException;
import java.util.Map;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@RequiredArgsConstructor
class CourseCoverStore {

    private final CourseRepository courses;
    private final AuditService audit;

    record StoredCover(String objectKey, String contentType) {
    }

    record CoverChange(CourseView course, Optional<String> previousKey) {
    }

    @Transactional(readOnly = true)
    public void requireCourse(String courseId) {
        if (!courses.existsById(courseId)) {
            throw notFound();
        }
    }

    @Transactional(readOnly = true)
    public Optional<StoredCover> find(String courseId) {
        Course course = courses.findById(courseId).orElseThrow(CourseCoverStore::notFound);
        return Optional.ofNullable(course.getCoverKey()).map(key -> new StoredCover(key, course.getCoverContentType()));
    }

    @Transactional
    public CoverChange replace(AuthenticatedUser user, String courseId, StoredCover cover) {
        return change(user, courseId, cover, "catalog.cover.replace");
    }

    @Transactional
    public CoverChange clear(AuthenticatedUser user, String courseId) {
        return change(user, courseId, null, "catalog.cover.remove");
    }

    private CoverChange change(AuthenticatedUser user, String courseId, StoredCover cover, String action) {
        Course locked = courses.findForUpdate(courseId).orElseThrow(CourseCoverStore::notFound);
        Optional<String> previousKey = Optional.ofNullable(locked.getCoverKey());
        courses.updateCover(courseId, cover == null ? null : cover.objectKey(), cover == null ? null : cover.contentType());
        audit.record(user, action, "course", courseId, "success", Map.of());
        CourseView view = courses.findById(courseId).map(Course::toView).orElseThrow(CourseCoverStore::notFound);
        return new CoverChange(view, previousKey);
    }

    private static ApiException notFound() {
        return ApiException.notFound("Course not found.");
    }
}
