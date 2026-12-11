package com.lighthouse.learning.people;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class PeopleDirectory {

    private final PersonDirectoryRepository entries;

    @Transactional(readOnly = true)
    public Optional<Person> personOf(String emailKey) {
        return entries.findByEmailKey(emailKey.strip().toLowerCase(Locale.ROOT)).map(PersonDirectoryEntry::toPerson);
    }

    @Transactional
    public void lockPerson(UUID personId) {
        entries.findLockedByPersonId(personId);
    }

    @Transactional(readOnly = true)
    public Optional<String> emailKeyOf(UUID personId) {
        return entries.findById(personId).map(PersonDirectoryEntry::getEmailKey);
    }

    @Transactional(readOnly = true)
    public Map<UUID, Person> peopleOf(Collection<UUID> personIds) {
        return entries.findAllById(personIds).stream()
                .map(PersonDirectoryEntry::toPerson)
                .collect(Collectors.toMap(Person::personId, Function.identity()));
    }

    @Transactional(readOnly = true)
    public Optional<Person> managerOf(UUID personId) {
        return entries.findById(personId)
                .map(PersonDirectoryEntry::getManagerPersonId)
                .flatMap(entries::findById)
                .filter(PersonDirectoryEntry::isActive)
                .map(PersonDirectoryEntry::toPerson);
    }

    @Transactional(readOnly = true)
    public boolean isDirectReport(UUID managerPersonId, UUID personId) {
        return entries.existsByPersonIdAndManagerPersonIdAndActiveTrue(personId, managerPersonId);
    }

    @Transactional(readOnly = true)
    public List<Person> directReports(UUID managerPersonId) {
        return entries.findByManagerPersonIdAndActiveTrueOrderByDisplayName(managerPersonId).stream()
                .map(PersonDirectoryEntry::toPerson)
                .toList();
    }

    @Transactional(readOnly = true)
    public Page<Person> activePeople(int page, int size) {
        Pageable pageable = PageRequest.of(page, size, Sort.by("displayName", "personId"));
        return entries.findByActiveTrue(pageable).map(PersonDirectoryEntry::toPerson);
    }
}
