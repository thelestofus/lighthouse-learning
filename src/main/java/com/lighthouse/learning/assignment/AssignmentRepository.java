package com.lighthouse.learning.assignment;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

interface AssignmentRepository extends JpaRepository<Assignment, String> {

    Page<Assignment> findByPersonId(UUID personId, Pageable pageable);

    Page<Assignment> findByPersonIdIn(Collection<UUID> personIds, Pageable pageable);

    List<Assignment> findByPersonIdInAndCourseIdAndType(Collection<UUID> personIds, String courseId, AssignmentType type);

    boolean existsByPersonIdAndCourseIdAndType(UUID personId, String courseId, AssignmentType type);

    Optional<Assignment> findByPersonIdAndCourseIdAndType(UUID personId, String courseId, AssignmentType type);

    List<Assignment> findByAssignmentIdInAndPersonId(Collection<String> assignmentIds, UUID personId);
}
