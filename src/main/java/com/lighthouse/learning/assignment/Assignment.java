package com.lighthouse.learning.assignment;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Table(name = "assignment")
public class Assignment {

    @Id
    @Column(name = "assignment_id")
    private String assignmentId;

    @Column(name = "person_id")
    private UUID personId;

    @Column(name = "course_id")
    private String courseId;

    @Enumerated(EnumType.STRING)
    private AssignmentType type;

    @Column(name = "assigned_by_person_id")
    private UUID assignedByPersonId;

    @Column(name = "assigned_date")
    private LocalDate assignedDate;

    @Column(name = "target_date")
    private LocalDate targetDate;

    @Enumerated(EnumType.STRING)
    private AssignmentState state;

    @Column(name = "created_at")
    private Instant createdAt;

    @Version
    private Long version;

    static Assignment create(NewAssignment assignment, Instant now) {
        Assignment created = new Assignment();
        created.assignmentId = assignment.assignmentId();
        created.personId = assignment.personId();
        created.courseId = assignment.courseId();
        created.type = assignment.type();
        created.assignedByPersonId = assignment.assignedByPersonId();
        created.assignedDate = assignment.assignedDate();
        created.targetDate = assignment.targetDate();
        created.state = assignment.type().initialState();
        created.createdAt = now;
        return created;
    }

    boolean isRecommendation() {
        return type == AssignmentType.RECOMMENDED;
    }

    boolean isAcceptable() {
        return isRecommendation() && state != AssignmentState.DECLINED;
    }

    boolean isAccepted() {
        return state == AssignmentState.ACCEPTED;
    }

    void accept() {
        if (!isAcceptable()) {
            throw new IllegalStateException("Only an open recommendation can be accepted");
        }
        this.state = AssignmentState.ACCEPTED;
    }
}
