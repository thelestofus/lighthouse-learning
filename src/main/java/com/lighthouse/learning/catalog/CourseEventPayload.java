package com.lighthouse.learning.catalog;

import java.math.BigDecimal;

record CourseEventPayload(String courseId, String title, String provider, String providerContentId, String category,
        BigDecimal durationHours, boolean active) {

    static CourseEventPayload of(Course course) {
        return new CourseEventPayload(course.getCourseId(), course.getTitle(), course.getProvider(), course.getProviderContentId(),
                course.getCategory(), course.getDurationHours(), course.isActive());
    }
}
