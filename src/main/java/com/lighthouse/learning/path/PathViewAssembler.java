package com.lighthouse.learning.path;

import com.lighthouse.learning.catalog.CourseService;
import com.lighthouse.learning.catalog.CourseView;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
class PathViewAssembler {

    private final LearningPathRepository paths;
    private final LearningPathModuleRepository modules;
    private final CompletionEvidence completionEvidence;
    private final CourseService courses;

    List<PathView> assemble(List<PathAssignment> assignments) {
        if (assignments.isEmpty()) {
            return List.of();
        }
        Set<String> pathIds = assignments.stream().map(PathAssignment::getPathId).collect(Collectors.toSet());
        Map<String, LearningPath> pathsById = paths.findAllById(pathIds).stream()
                .collect(Collectors.toMap(LearningPath::getPathId, Function.identity()));
        Map<String, List<LearningPathModule>> modulesByPath = modules.findByPathIdInOrderBySequence(pathIds).stream()
                .collect(Collectors.groupingBy(LearningPathModule::getPathId));
        Set<String> courseIds = courseIdsOf(modulesByPath.values());
        Map<String, CourseView> courseViews = courses.findAll(courseIds);
        Map<UUID, Map<String, ModuleEvidenceView>> completed = evidenceOf(assignments, courseIds);
        return assignments.stream()
                .map(assignment -> view(assignment, pathsById.get(assignment.getPathId()),
                        modulesByPath.getOrDefault(assignment.getPathId(), List.of()), courseViews,
                        completed.getOrDefault(assignment.getPersonId(), Map.of())))
                .toList();
    }

    private PathView view(PathAssignment assignment, LearningPath path, List<LearningPathModule> pathModules,
            Map<String, CourseView> courseViews, Map<String, ModuleEvidenceView> evidence) {
        PathProgress progress = PathProgress.of(pathModules, evidence.keySet());
        List<PathModuleView> moduleViews = pathModules.stream().map(module -> moduleView(module, courseViews, evidence)).toList();
        return new PathView(assignment.getPathAssignmentId(), assignment.getPersonId(), assignment.getPathId(), path.getName(),
                assignment.getAssignedDate(), assignment.getTargetDate(), progress.mandatoryModules(),
                progress.completedModules(), progress.percent(), progress.status(), progress.validationError(), moduleViews);
    }

    private static PathModuleView moduleView(LearningPathModule module, Map<String, CourseView> courseViews,
            Map<String, ModuleEvidenceView> evidence) {
        Optional<CourseView> course = Optional.ofNullable(courseViews.get(module.getCourseId()));
        ModuleEvidenceView moduleEvidence = evidence.get(module.getCourseId());
        return new PathModuleView(module.getSequence(), module.getModuleId(), module.getCourseId(),
                course.map(CourseView::title).orElse(null), course.map(CourseView::provider).orElse(null), module.isMandatory(),
                moduleEvidence != null, moduleEvidence == null ? null : moduleEvidence.completedOn(), moduleEvidence);
    }

    private Map<UUID, Map<String, ModuleEvidenceView>> evidenceOf(List<PathAssignment> assignments, Collection<String> courseIds) {
        Set<UUID> personIds = assignments.stream().map(PathAssignment::getPersonId).collect(Collectors.toSet());
        return completionEvidence.ofPeopleForCourses(personIds, courseIds).stream()
                .collect(Collectors.groupingBy(CompletionRecord::personId, Collectors.groupingBy(CompletionRecord::courseId,
                        Collectors.collectingAndThen(Collectors.toList(), ModuleEvidenceView::of))));
    }

    private static Set<String> courseIdsOf(Collection<List<LearningPathModule>> moduleLists) {
        return moduleLists.stream().flatMap(List::stream).map(LearningPathModule::getCourseId).collect(Collectors.toSet());
    }
}
