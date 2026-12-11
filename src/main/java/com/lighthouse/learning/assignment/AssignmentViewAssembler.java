package com.lighthouse.learning.assignment;

import com.lighthouse.learning.catalog.CourseService;
import com.lighthouse.learning.catalog.CourseView;
import com.lighthouse.learning.people.PeopleDirectory;
import com.lighthouse.learning.people.Person;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
class AssignmentViewAssembler {

    private final CourseService courses;
    private final PeopleDirectory directory;

    List<AssignmentView> assemble(List<Assignment> assignments) {
        Map<String, CourseView> courseById = courses.findAll(assignments.stream().map(Assignment::getCourseId).distinct().toList());
        Map<UUID, Person> people = directory.peopleOf(personIds(assignments));
        return assignments.stream()
                .map(assignment -> viewOf(assignment, courseById.get(assignment.getCourseId()), people))
                .toList();
    }

    private static Set<UUID> personIds(List<Assignment> assignments) {
        Set<UUID> ids = new HashSet<>(assignments.stream().map(Assignment::getPersonId).toList());
        assignments.stream().map(Assignment::getAssignedByPersonId).filter(Objects::nonNull).forEach(ids::add);
        return ids;
    }

    private static AssignmentView viewOf(Assignment assignment, CourseView course, Map<UUID, Person> people) {
        return new AssignmentView(assignment.getAssignmentId(), assignment.getPersonId(),
                nameOf(people.get(assignment.getPersonId())), assignment.getCourseId(), course == null ? null : course.title(),
                course == null ? null : course.provider(), course == null ? null : course.durationHours(), assignment.getType(),
                assignment.getAssignedByPersonId(), assignment.getAssignedByPersonId() == null ? null
                        : nameOf(people.get(assignment.getAssignedByPersonId())),
                assignment.getAssignedDate(), assignment.getTargetDate(), assignment.getState(), assignment.getVersion());
    }

    private static String nameOf(Person person) {
        return person == null ? null : person.displayName();
    }
}
