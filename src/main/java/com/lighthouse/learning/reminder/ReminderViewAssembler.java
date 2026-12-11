package com.lighthouse.learning.reminder;

import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

@Component
@RequiredArgsConstructor
class ReminderViewAssembler {

    private static final TypeReference<List<String>> COURSE_IDS = new TypeReference<>() {
    };

    private final JsonMapper mapper;

    ReminderView assemble(Reminder reminder, List<ReminderRecipient> recipients) {
        List<ReminderRecipientView> views = recipients.stream()
                .map(recipient -> new ReminderRecipientView(recipient.getPersonId(), courseIds(recipient)))
                .toList();
        return new ReminderView(reminder.getId(), reminder.getDueBy(), reminder.getMessage(), reminder.getCreatedAt(), views);
    }

    String serialize(List<String> courseIds) {
        return mapper.writeValueAsString(courseIds);
    }

    List<String> courseIds(ReminderRecipient recipient) {
        return mapper.readValue(recipient.getCourses(), COURSE_IDS);
    }
}
