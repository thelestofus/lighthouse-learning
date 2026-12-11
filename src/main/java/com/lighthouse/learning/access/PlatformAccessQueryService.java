package com.lighthouse.learning.access;

import com.lighthouse.learning.people.PeopleDirectory;
import com.lighthouse.learning.people.Person;
import com.lighthouse.learning.platform.web.PageView;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class PlatformAccessQueryService {

    private final PlatformAccessRepository accesses;
    private final PeopleDirectory directory;

    @Transactional(readOnly = true)
    public PersonAccessView mine(UUID personId) {
        return viewsOf(List.of(personId)).get(0);
    }

    @Transactional(readOnly = true)
    public List<PersonAccessView> team(UUID managerPersonId) {
        List<UUID> reports = directory.directReports(managerPersonId).stream().map(Person::personId).toList();
        return viewsOf(reports);
    }

    @Transactional(readOnly = true)
    public PageView<PersonAccessView> all(int page, int size) {
        Page<Person> people = directory.activePeople(page, size);
        return PageView.of(people, viewsOf(people.getContent().stream().map(Person::personId).toList()));
    }

    private List<PersonAccessView> viewsOf(List<UUID> personIds) {
        if (personIds.isEmpty()) {
            return List.of();
        }
        List<String> platforms = accesses.findPlatforms();
        Map<UUID, Map<String, PlatformAccess>> byPerson = accesses.findByPersonIdIn(personIds).stream()
                .collect(Collectors.groupingBy(PlatformAccess::getPersonId,
                        Collectors.toMap(PlatformAccess::getPlatform, Function.identity())));
        return personIds.stream()
                .map(personId -> new PersonAccessView(personId, platformViews(platforms, byPerson.getOrDefault(personId, Map.of()))))
                .toList();
    }

    private static List<PlatformAccessView> platformViews(Collection<String> platforms, Map<String, PlatformAccess> records) {
        return platforms.stream().map(platform -> platformView(platform, records.get(platform))).toList();
    }

    private static PlatformAccessView platformView(String platform, PlatformAccess record) {
        if (record == null) {
            return new PlatformAccessView(platform, PlatformAccessState.UNKNOWN, null);
        }
        return new PlatformAccessView(platform, record.getState(), record.getRenewalDate());
    }
}
