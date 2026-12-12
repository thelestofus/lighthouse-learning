package com.lighthouse.learning.notification;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Table(name = "notification_settings")
public class NotificationSettings {

    static final short SINGLETON_ID = 1;

    @Id
    private short id;

    @Enumerated(EnumType.STRING)
    @Column(name = "transition_frequency")
    private TransitionFrequency transitionFrequency;

    @Column(name = "changed_by")
    private String changedBy;

    @Column(name = "changed_at")
    private Instant changedAt;

    @Version
    private long version;

    void change(TransitionFrequency frequency, String author, Instant now) {
        this.transitionFrequency = frequency;
        this.changedBy = author;
        this.changedAt = now;
    }
}
