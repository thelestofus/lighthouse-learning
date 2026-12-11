package com.lighthouse.learning.path;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;
import java.io.Serializable;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@IdClass(LearningPathModule.Key.class)
@Table(name = "learning_path_module")
class LearningPathModule {

    @Id
    @Column(name = "path_id")
    private String pathId;

    @Id
    @Column(name = "module_id")
    private String moduleId;

    @Column(name = "course_id")
    private String courseId;

    private boolean mandatory;

    private int sequence;

    LearningPathModule(String pathId, String moduleId, String courseId, boolean mandatory, int sequence) {
        this.pathId = pathId;
        this.moduleId = moduleId;
        this.courseId = courseId;
        this.mandatory = mandatory;
        this.sequence = sequence;
    }

    boolean redefine(String newCourseId, boolean newMandatory, int newSequence) {
        boolean changed = !courseId.equals(newCourseId) || mandatory != newMandatory || sequence != newSequence;
        this.courseId = newCourseId;
        this.mandatory = newMandatory;
        this.sequence = newSequence;
        return changed;
    }

    record Key(String pathId, String moduleId) implements Serializable {
    }
}
