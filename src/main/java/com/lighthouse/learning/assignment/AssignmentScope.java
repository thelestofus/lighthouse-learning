package com.lighthouse.learning.assignment;

import com.lighthouse.learning.people.PeopleDirectory;
import com.lighthouse.learning.people.Person;
import com.lighthouse.learning.platform.security.LighthouseRole;
import com.lighthouse.learning.platform.web.ApiException;
import java.util.Collection;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class AssignmentScope {

    private final PeopleDirectory directory;

    public void requireAssignable(LighthouseRole role, Person assigner, Collection<UUID> personIds) {
        if (role == LighthouseRole.MANAGER) {
            requireDirectReports(assigner, personIds);
        } else {
            requireActivePeople(personIds);
        }
    }

    private void requireDirectReports(Person manager, Collection<UUID> personIds) {
        Set<UUID> reports = directory.directReports(manager.personId()).stream().map(Person::personId).collect(Collectors.toSet());
        if (!reports.containsAll(personIds)) {
            throw ApiException.notFound("Person not found.");
        }
    }

    private void requireActivePeople(Collection<UUID> personIds) {
        Map<UUID, Person> known = directory.peopleOf(personIds);
        if (!personIds.stream().allMatch(id -> known.containsKey(id) && known.get(id).active())) {
            throw ApiException.badRequest("Every selected person must be active in the directory.");
        }
    }
}
