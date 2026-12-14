package com.lighthouse.learning.path;

import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

interface PathAssignmentRepository extends JpaRepository<PathAssignment, String> {

    List<PathAssignment> findByPersonIdOrderByAssignedDateDescPathAssignmentId(UUID personId);

    Page<PathAssignment> findByPersonIdIn(Collection<UUID> personIds, Pageable pageable);

    boolean existsByPersonIdAndPathId(UUID personId, String pathId);

    List<PathAssignment> findByPersonIdAndPathIdIn(UUID personId, Collection<String> pathIds);
}
