package com.lighthouse.learning.path;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;
import java.io.Serializable;
import java.time.LocalDate;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@IdClass(ModuleCompletion.Key.class)
@Table(name = "module_completion")
class ModuleCompletion {

    @Id
    @Column(name = "person_id")
    private UUID personId;

    @Id
    @Column(name = "course_id")
    private String courseId;

    @Id
    @Column(name = "activity_id")
    private String activityId;

    @Column(name = "completed_on")
    private LocalDate completedOn;

    ModuleCompletion(UUID personId, String courseId, String activityId, LocalDate completedOn) {
        this.personId = personId;
        this.courseId = courseId;
        this.activityId = activityId;
        this.completedOn = completedOn;
    }

    record Key(UUID personId, String courseId, String activityId) implements Serializable {
    }
}
