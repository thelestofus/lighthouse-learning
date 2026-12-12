package com.lighthouse.learning.notification;

import com.lighthouse.learning.platform.persistence.JsonMapConverter;
import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Table(name = "notification")
public class Notification {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "recipient_person_id")
    private UUID recipientPersonId;

    private String type;

    @Convert(converter = JsonMapConverter.class)
    private Map<String, String> params;

    @Column(name = "recipient_role")
    private String recipientRole;

    @Column(name = "source_event_id")
    private UUID sourceEventId;

    @Column(name = "created_at")
    private Instant createdAt;

    @Column(name = "read_at")
    private Instant readAt;

    Notification(UUID recipientPersonId, String recipientRole, String type, Map<String, String> params, UUID sourceEventId,
            Instant createdAt) {
        this.recipientPersonId = recipientPersonId;
        this.recipientRole = recipientRole;
        this.type = type;
        this.params = params;
        this.sourceEventId = sourceEventId;
        this.createdAt = createdAt;
    }

    void markRead(Instant now) {
        if (readAt == null) {
            this.readAt = now;
        }
    }
}
