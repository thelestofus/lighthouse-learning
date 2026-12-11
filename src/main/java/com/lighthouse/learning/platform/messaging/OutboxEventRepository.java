package com.lighthouse.learning.platform.messaging;

import jakarta.persistence.LockModeType;
import jakarta.persistence.QueryHint;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.QueryHints;
import org.springframework.data.repository.query.Param;

public interface OutboxEventRepository extends JpaRepository<OutboxEvent, UUID> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @QueryHints(@QueryHint(name = "jakarta.persistence.lock.timeout", value = "-2"))
    @Query("""
            select e from OutboxEvent e
            where e.sentAt is null and e.attempts < :maxAttempts and e.nextAttemptAt <= :now
            order by e.createdAt, e.id
            """)
    List<OutboxEvent> lockDue(@Param("now") Instant now, @Param("maxAttempts") int maxAttempts, Pageable pageable);

    @Query("""
            select e.id from OutboxEvent e
            where e.sentAt is not null and e.sentAt < :cutoff
            order by e.sentAt
            """)
    List<UUID> findSentBefore(@Param("cutoff") Instant cutoff, Pageable pageable);
}
