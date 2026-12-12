package com.lighthouse.learning.catalog;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.math.BigDecimal;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.springframework.util.StringUtils;

@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Table(name = "course")
class Course {

    @Id
    @Column(name = "course_id")
    private String courseId;

    private String provider;

    @Column(name = "provider_content_id")
    private String providerContentId;

    private String title;

    private String description;

    private String category;

    @Column(name = "duration_hours")
    private BigDecimal durationHours;

    @Column(name = "cost_eur")
    private BigDecimal costEur;

    private boolean active;

    @Column(name = "external_url")
    private String externalUrl;

    @Column(name = "cover_key")
    private String coverKey;

    @Column(name = "cover_content_type")
    private String coverContentType;

    @Version
    private Long version;

    static Course create(String courseId, CourseCommand command) {
        Course course = new Course();
        course.courseId = courseId;
        course.apply(command);
        return course;
    }

    void apply(CourseCommand command) {
        this.provider = blankToNull(command.provider());
        this.providerContentId = blankToNull(command.providerContentId());
        this.title = command.title().strip();
        this.description = blankToNull(command.description());
        this.category = blankToNull(command.category());
        this.durationHours = command.durationHours();
        this.costEur = command.costEur();
        this.active = command.active();
        this.externalUrl = blankToNull(command.externalUrl());
    }

    void refreshFromCatalogue(CourseCommand command) {
        String keptDescription = description;
        apply(command);
        if (description == null) {
            description = keptDescription;
        }
    }

    void deactivate() {
        this.active = false;
    }

    CourseView toView() {
        return new CourseView(courseId, title, description, provider, providerContentId, category, durationHours, costEur, active,
                externalUrl, version, coverToken());
    }

    private String coverToken() {
        return coverKey == null ? null : coverKey.substring(coverKey.lastIndexOf('/') + 1);
    }

    private static String blankToNull(String value) {
        return StringUtils.hasText(value) ? value.strip() : null;
    }
}
