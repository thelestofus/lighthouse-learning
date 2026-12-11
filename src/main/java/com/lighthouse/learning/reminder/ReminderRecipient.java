package com.lighthouse.learning.reminder;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;
import java.io.Serializable;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@IdClass(ReminderRecipient.Key.class)
@Table(name = "reminder_recipient")
class ReminderRecipient {

    @Id
    @Column(name = "reminder_id")
    private UUID reminderId;

    @Id
    @Column(name = "person_id")
    private UUID personId;

    private String courses;

    ReminderRecipient(UUID reminderId, UUID personId, String courses) {
        this.reminderId = reminderId;
        this.personId = personId;
        this.courses = courses;
    }

    record Key(UUID reminderId, UUID personId) implements Serializable {
    }
}
