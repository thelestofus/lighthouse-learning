package com.lighthouse.learning.reminder;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

interface ReminderRecipientRepository extends JpaRepository<ReminderRecipient, ReminderRecipient.Key> {

    @Query("""
            select distinct recipient.personId from ReminderRecipient recipient, Reminder reminder
            where recipient.reminderId = reminder.id and reminder.managerPersonId = :managerId
              and reminder.message = :message and reminder.dueBy = :dueBy and reminder.createdAt > :since
            """)
    Set<UUID> alreadyNotified(UUID managerId, String message, LocalDate dueBy, Instant since);

    List<ReminderRecipient> findByReminderIdIn(Collection<UUID> reminderIds);
}
