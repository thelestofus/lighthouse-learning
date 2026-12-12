package com.lighthouse.learning.request;

import com.lighthouse.learning.catalog.CourseService;
import com.lighthouse.learning.catalog.CourseView;
import com.lighthouse.learning.certification.CertificationDirectory;
import com.lighthouse.learning.people.PeopleDirectory;
import com.lighthouse.learning.people.Person;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
class RequestViewAssembler {

    private final ApprovalDecisionRepository decisions;
    private final CourseService courses;
    private final CertificationDirectory certifications;
    private final PeopleDirectory directory;

    RequestView assemble(TrainingRequest request) {
        return assemble(List.of(request)).get(0);
    }

    List<RequestView> assemble(List<TrainingRequest> requests) {
        List<String> requestIds = requests.stream().map(TrainingRequest::getRequestId).toList();
        Map<String, List<ApprovalDecision>> decisionsByRequest = decisions.findByRequestIdInOrderBySequence(requestIds).stream()
                .collect(Collectors.groupingBy(ApprovalDecision::getRequestId));
        Map<String, CourseView> courseById = courses.findAll(requests.stream().map(TrainingRequest::getCourseId).filter(Objects::nonNull).toList());
        Map<String, String> certificationNames = certifications.namesOf(
                requests.stream().map(TrainingRequest::getCertificationId).filter(Objects::nonNull).toList());
        Map<UUID, Person> people = people(requests, decisionsByRequest.values());
        return requests.stream()
                .map(request -> viewOf(request, decisionsByRequest.getOrDefault(request.getRequestId(), List.of()),
                        courseById.get(request.getCourseId()), certificationNames, people))
                .toList();
    }

    private Map<UUID, Person> people(List<TrainingRequest> requests, Collection<List<ApprovalDecision>> decisionLists) {
        Set<UUID> ids = new HashSet<>(requests.stream().map(TrainingRequest::getRequesterPersonId).toList());
        decisionLists.stream().flatMap(List::stream).map(ApprovalDecision::getDeciderPersonId).filter(Objects::nonNull)
                .forEach(ids::add);
        Map<UUID, Person> people = new HashMap<>(directory.peopleOf(ids));
        Set<UUID> managerIds = people.values().stream().map(Person::managerPersonId).filter(Objects::nonNull)
                .collect(Collectors.toSet());
        people.putAll(directory.peopleOf(managerIds));
        return people;
    }

    private RequestView viewOf(TrainingRequest request, List<ApprovalDecision> decided, CourseView course,
            Map<String, String> certificationNames, Map<UUID, Person> people) {
        Person requester = people.get(request.getRequesterPersonId());
        List<RequestView.DecisionView> decisionViews = decided.stream().map(decision -> decisionView(decision, people)).toList();
        boolean pending = request.isPending();
        return new RequestView(request.getRequestId(), request.getRequesterPersonId(), nameOf(requester),
                requester == null ? null : requester.primaryBu(), request.getCourseId(),
                course == null ? null : course.title(), course == null ? null : course.provider(),
                course == null ? null : course.durationHours(), request.getCostEur(), request.getCurrency(),
                request.isPaid(), request.getRequestDate(), request.getJustification(), request.getState(),
                request.getStage(), request.getVersion(), pending ? request.getUpdatedAt() : null,
                pending ? null : request.getUpdatedAt(), managerName(requester, people), RequestSteps.of(request, decisionViews),
                decisionViews, request.getCertificationId(), certificationNames.get(request.getCertificationId()));
    }

    private static RequestView.DecisionView decisionView(ApprovalDecision decision, Map<UUID, Person> people) {
        return new RequestView.DecisionView(decision.getSequence(), decision.getStage(), decision.getDecision(),
                nameOf(people.get(decision.getDeciderPersonId())), decision.getComment(), decision.getDecidedAt());
    }

    private static String managerName(Person requester, Map<UUID, Person> people) {
        return requester == null || requester.managerPersonId() == null ? null : nameOf(people.get(requester.managerPersonId()));
    }

    private static String nameOf(Person person) {
        return person == null ? null : person.displayName();
    }
}
