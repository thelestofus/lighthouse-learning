package com.lighthouse.learning.assistant;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

interface AssistantTurnRepository extends JpaRepository<AssistantTurn, UUID> {

    List<AssistantTurn> findByConversationIdOrderBySequenceAsc(UUID conversationId);

    List<AssistantTurn> findTop6ByConversationIdOrderBySequenceDesc(UUID conversationId);

    @Query("select coalesce(max(turn.sequence), 0) from AssistantTurn turn where turn.conversationId = :conversationId")
    int lastSequence(UUID conversationId);
}
