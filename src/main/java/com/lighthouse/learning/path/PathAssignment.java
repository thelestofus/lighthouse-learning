package com.lighthouse.learning.path;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Table(name = "path_assignment")
class PathAssignment {

    @Id
    @Column(name = "path_assignment_id")
    private String pathAssignmentId;

    @Column(name = "person_id")
    private UUID personId;

    @Column(name = "path_id")
    private String pathId;

    @Column(name = "assigned_date")
    private LocalDate assignedDate;

    @Column(name = "target_date")
    private LocalDate targetDate;

    @Column(name = "created_at")
    private Instant createdAt;

    PathAssignment(String pathAssignmentId, UUID personId, String pathId, LocalDate assignedDate, LocalDate targetDate,
            Instant createdAt) {
        this.pathAssignmentId = pathAssignmentId;
        this.personId = personId;
        this.pathId = pathId;
        this.assignedDate = assignedDate;
        this.targetDate = targetDate;
        this.createdAt = createdAt;
    }
}
