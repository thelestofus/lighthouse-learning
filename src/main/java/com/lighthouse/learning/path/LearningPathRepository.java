package com.lighthouse.learning.path;

import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

interface LearningPathRepository extends JpaRepository<LearningPath, String> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from LearningPath p where p.pathId = :id")
    Optional<LearningPath> findForUpdate(@Param("id") String id);

    Page<LearningPath> findByPathIdContainingIgnoreCaseOrNameContainingIgnoreCase(String id, String name, Pageable pageable);
}
