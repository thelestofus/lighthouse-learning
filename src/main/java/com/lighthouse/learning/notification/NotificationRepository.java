package com.lighthouse.learning.notification;

import java.time.Instant;
import java.util.Collection;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

interface NotificationRepository extends JpaRepository<Notification, UUID> {

    @Query("""
            select n from Notification n
            where n.recipientPersonId = :personId and (n.recipientRole is null or n.recipientRole = :role)
            """)
    Page<Notification> findVisible(@Param("personId") UUID personId, @Param("role") String role, Pageable pageable);

    @Query("""
            select n from Notification n
            where n.recipientPersonId = :personId and (n.recipientRole is null or n.recipientRole = :role)
                and n.readAt is null
            """)
    Page<Notification> findVisibleUnread(@Param("personId") UUID personId, @Param("role") String role, Pageable pageable);

    @Query("""
            select n from Notification n
            where n.id = :id and n.recipientPersonId = :personId and (n.recipientRole is null or n.recipientRole = :role)
            """)
    Optional<Notification> findVisibleById(@Param("id") UUID id, @Param("personId") UUID personId, @Param("role") String role);

    @Modifying
    @Query("""
            update Notification n set n.readAt = :now
            where n.recipientPersonId = :personId and (n.recipientRole is null or n.recipientRole = :role)
                and n.readAt is null
            """)
    int markVisibleUnreadRead(@Param("personId") UUID personId, @Param("role") String role, @Param("now") Instant now);

    @Modifying
    @Query("""
            update Notification n set n.readAt = :now
            where n.id in :ids and n.recipientPersonId = :personId and (n.recipientRole is null or n.recipientRole = :role)
                and n.readAt is null
            """)
    int markListedRead(@Param("personId") UUID personId, @Param("role") String role, @Param("ids") Collection<UUID> ids,
            @Param("now") Instant now);

    boolean existsByRecipientPersonIdAndTypeAndSourceEventId(UUID recipientPersonId, String type, UUID sourceEventId);

    boolean existsByRecipientPersonIdAndRecipientRoleAndTypeAndSourceEventId(UUID recipientPersonId, String recipientRole,
            String type, UUID sourceEventId);

    boolean existsByRecipientPersonIdAndRecipientRoleIsNullAndTypeAndSourceEventId(UUID recipientPersonId, String type,
            UUID sourceEventId);
}
