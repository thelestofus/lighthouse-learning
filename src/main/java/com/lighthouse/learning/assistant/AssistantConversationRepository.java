package com.lighthouse.learning.assistant;

import jakarta.persistence.LockModeType;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

interface AssistantConversationRepository extends JpaRepository<AssistantConversation, UUID> {

    String FOR_OWNER = "select c from AssistantConversation c where c.ownerPersonId = :personId "
            + "and (c.ownerRole is null or c.ownerRole = :role)";

    @Query(FOR_OWNER)
    Page<AssistantConversation> list(UUID personId, String role, Pageable pageable);

    @Query(FOR_OWNER + " and c.id = :id")
    Optional<AssistantConversation> findOwned(UUID id, UUID personId, String role);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query(FOR_OWNER + " and c.id = :id")
    Optional<AssistantConversation> lockOwned(UUID id, UUID personId, String role);
}
