package com.lighthouse.learning.reminder;

import com.lighthouse.learning.platform.web.PageView;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class ReminderQueryService {

    private final ReminderRepository reminders;
    private final ReminderRecipientRepository recipients;
    private final ReminderViewAssembler assembler;

    @Transactional(readOnly = true)
    public PageView<ReminderView> sent(UUID managerPersonId, int page, int size) {
        Page<Reminder> found = reminders.findByManagerPersonId(managerPersonId,
                PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt", "id")));
        Map<UUID, List<ReminderRecipient>> byReminder = recipients
                .findByReminderIdIn(found.getContent().stream().map(Reminder::getId).toList()).stream()
                .collect(Collectors.groupingBy(ReminderRecipient::getReminderId));
        List<ReminderView> views = found.getContent().stream()
                .map(reminder -> assembler.assemble(reminder, byReminder.getOrDefault(reminder.getId(), List.of())))
                .toList();
        return PageView.of(found, views);
    }
}
