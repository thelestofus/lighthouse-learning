package com.lighthouse.learning.reminder;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

interface ReminderRepository extends JpaRepository<Reminder, UUID> {

    Page<Reminder> findByManagerPersonId(UUID managerPersonId, Pageable pageable);

    long countByManagerPersonIdAndCreatedAtAfter(UUID managerPersonId, Instant after);

    Optional<Reminder> findFirstByManagerPersonIdAndCreatedAtAfterOrderByCreatedAtAsc(UUID managerPersonId, Instant after);
}
