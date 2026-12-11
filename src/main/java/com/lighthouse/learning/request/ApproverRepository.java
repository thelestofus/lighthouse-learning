package com.lighthouse.learning.request;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

interface ApproverRepository extends JpaRepository<Approver, Approver.Key> {

    List<Approver> findByStage(RequestStage stage);

    boolean existsByStageAndPersonId(RequestStage stage, UUID personId);
}
