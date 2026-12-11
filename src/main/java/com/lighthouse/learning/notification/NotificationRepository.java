package com.lighthouse.learning.notification;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

interface NotificationRepository extends JpaRepository<Notification, UUID> {

    Page<Notification> findByRecipientPersonId(UUID recipientPersonId, Pageable pageable);

    Page<Notification> findByRecipientPersonIdAndReadAtIsNull(UUID recipientPersonId, Pageable pageable);

    Optional<Notification> findByIdAndRecipientPersonId(UUID id, UUID recipientPersonId);

    boolean existsByRecipientPersonIdAndTypeAndSourceEventId(UUID recipientPersonId, String type, UUID sourceEventId);
}
