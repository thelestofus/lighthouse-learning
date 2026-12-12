package com.lighthouse.learning.request;

import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

interface TrainingRequestRepository extends JpaRepository<TrainingRequest, String> {

    List<TrainingRequest> findByCertificationIdIn(Collection<String> certificationIds);

    Page<TrainingRequest> findByRequesterPersonId(UUID requesterPersonId, Pageable pageable);

    @Query("select r from TrainingRequest r where r.state = com.lighthouse.learning.request.RequestState.PENDING and r.stage = :stage")
    Page<TrainingRequest> findPendingAt(@Param("stage") RequestStage stage, Pageable pageable);

    @Query("""
            select r from TrainingRequest r
            where r.state = com.lighthouse.learning.request.RequestState.PENDING and r.stage = :stage and r.requesterPersonId in :requesters
            """)
    Page<TrainingRequest> findPendingAtFor(@Param("stage") RequestStage stage,
            @Param("requesters") Collection<UUID> requesters, Pageable pageable);

    @Query("""
            select r from TrainingRequest r
            where r.requestId in (select d.requestId from ApprovalDecision d where d.stage = :stage)
            """)
    Page<TrainingRequest> findDecidedAt(@Param("stage") RequestStage stage, Pageable pageable);

    @Query("""
            select r from TrainingRequest r
            where r.requestId in (select d.requestId from ApprovalDecision d
                                  where d.stage = :stage and d.deciderPersonId = :decider)
            """)
    Page<TrainingRequest> findDecidedAtBy(@Param("stage") RequestStage stage, @Param("decider") UUID decider,
            Pageable pageable);
}
