package com.lighthouse.learning.certification;

import jakarta.persistence.LockModeType;
import jakarta.persistence.QueryHint;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.QueryHints;
import org.springframework.data.repository.query.Param;

interface CertificationRepository extends JpaRepository<Certification, String> {

    Page<Certification> findByPersonId(UUID personId, Pageable pageable);

    Page<Certification> findByPersonIdIn(Collection<UUID> personIds, Pageable pageable);

    List<Certification> findByRenewsCertificationIdInOrderByCreatedAtDesc(Collection<String> renewedIds);

    Page<Certification> findByState(CertificationState state, Pageable pageable);

    @Query("""
            select c.createdAt from Certification c
            where c.personId = :personId and c.evidenceObjectKey is not null and c.createdAt > :since
            order by c.createdAt
            """)
    List<Instant> findUploadTimesSince(@Param("personId") UUID personId, @Param("since") Instant since, Pageable pageable);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @QueryHints(@QueryHint(name = "jakarta.persistence.lock.timeout", value = "-2"))
    @Query("""
            select c from Certification c
            where c.state = com.lighthouse.learning.certification.CertificationState.VALIDATED and c.expirationDate < :today
            order by c.expirationDate, c.certificationId
            """)
    List<Certification> lockExpiredBefore(@Param("today") LocalDate today, Pageable pageable);
}
