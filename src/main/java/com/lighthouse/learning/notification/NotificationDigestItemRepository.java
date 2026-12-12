package com.lighthouse.learning.notification;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

interface NotificationDigestItemRepository extends JpaRepository<NotificationDigestItem, UUID> {

    interface PendingDay {

        UUID getRecipientPersonId();

        String getDay();
    }

    boolean existsByRecipientPersonIdAndTypeAndSourceEventId(UUID recipientPersonId, String type, UUID sourceEventId);

    @Query(value = """
            SELECT recipient_person_id AS recipientPersonId, to_char(created_at AT TIME ZONE 'UTC', 'YYYY-MM-DD') AS day
            FROM learning.notification_digest_item
            WHERE digested_at IS NULL AND created_at < :before
            GROUP BY recipient_person_id, to_char(created_at AT TIME ZONE 'UTC', 'YYYY-MM-DD')
            ORDER BY min(created_at), recipient_person_id
            LIMIT :limit
            """, nativeQuery = true)
    List<PendingDay> findPendingDaysBefore(Instant before, int limit);

    @Query(value = "SELECT pg_try_advisory_xact_lock(hashtextextended(:key, 0))", nativeQuery = true)
    boolean tryLockDay(String key);

    @Query(value = """
            SELECT * FROM learning.notification_digest_item
            WHERE digested_at IS NULL AND recipient_person_id = :recipient AND created_at >= :from AND created_at < :to
            ORDER BY created_at, id
            FOR UPDATE SKIP LOCKED
            """, nativeQuery = true)
    List<NotificationDigestItem> lockPendingOfDay(UUID recipient, Instant from, Instant to);
}
