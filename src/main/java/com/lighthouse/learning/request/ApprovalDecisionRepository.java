package com.lighthouse.learning.request;

import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

interface ApprovalDecisionRepository extends JpaRepository<ApprovalDecision, UUID> {

    List<ApprovalDecision> findByRequestIdInOrderBySequence(Collection<String> requestIds);

    int countByRequestId(String requestId);

    boolean existsByApprovalId(String approvalId);

    boolean existsByRequestIdAndStage(String requestId, RequestStage stage);
}
