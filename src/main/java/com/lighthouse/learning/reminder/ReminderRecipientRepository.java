package com.lighthouse.learning.reminder;

import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

interface ReminderRecipientRepository extends JpaRepository<ReminderRecipient, ReminderRecipient.Key> {

    List<ReminderRecipient> findByReminderIdIn(Collection<UUID> reminderIds);
}
