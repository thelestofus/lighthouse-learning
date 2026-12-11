package com.lighthouse.learning.people;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

interface PersonDirectoryRepository extends JpaRepository<PersonDirectoryEntry, UUID> {

    Optional<PersonDirectoryEntry> findByEmailKey(String emailKey);

    List<PersonDirectoryEntry> findByManagerPersonIdAndActiveTrueOrderByDisplayName(UUID managerPersonId);

    boolean existsByPersonIdAndManagerPersonIdAndActiveTrue(UUID personId, UUID managerPersonId);

    @Query("select max(p.updatedAt) from PersonDirectoryEntry p")
    Optional<Instant> latestUpdate();
}
