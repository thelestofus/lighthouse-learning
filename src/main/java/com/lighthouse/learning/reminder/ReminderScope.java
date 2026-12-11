package com.lighthouse.learning.reminder;

import com.lighthouse.learning.people.PeopleDirectory;
import com.lighthouse.learning.people.Person;
import com.lighthouse.learning.platform.web.ApiException;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
class ReminderScope {

    private final PeopleDirectory directory;

    void requireDirectReports(UUID managerPersonId, List<UUID> personIds) {
        Set<UUID> team = directory.directReports(managerPersonId).stream().map(Person::personId).collect(Collectors.toSet());
        if (!team.containsAll(personIds)) {
            throw ApiException.notFound("Person not found in your team.");
        }
    }
}
