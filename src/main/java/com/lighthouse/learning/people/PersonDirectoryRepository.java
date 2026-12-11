package com.lighthouse.learning.people;

import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

interface PersonDirectoryRepository extends JpaRepository<PersonDirectoryEntry, UUID> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<PersonDirectoryEntry> findLockedByPersonId(UUID personId);

    Optional<PersonDirectoryEntry> findByEmailKey(String emailKey);

    List<PersonDirectoryEntry> findByManagerPersonIdAndActiveTrueOrderByDisplayName(UUID managerPersonId);

    Page<PersonDirectoryEntry> findByActiveTrue(Pageable pageable);

    boolean existsByPersonIdAndManagerPersonIdAndActiveTrue(UUID personId, UUID managerPersonId);

    @Query("select max(p.updatedAt) from PersonDirectoryEntry p")
    Optional<Instant> latestUpdate();
}
