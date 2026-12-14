package com.lighthouse.learning.path;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Table(name = "learning_path")
class LearningPath {

    @Id
    @Column(name = "path_id")
    private String pathId;

    private String name;

    private long revision;

    void changed() {
        revision++;
    }

    LearningPath(String pathId, String name) {
        this.pathId = pathId;
        this.name = name;
    }

    boolean rename(String newName) {
        boolean changed = !name.equals(newName);
        this.name = newName;
        return changed;
    }
}
