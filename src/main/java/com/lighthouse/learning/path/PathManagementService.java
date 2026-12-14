package com.lighthouse.learning.path;

import com.lighthouse.learning.assignment.AssignmentScope;
import com.lighthouse.learning.catalog.CourseService;
import com.lighthouse.learning.catalog.CourseView;
import com.lighthouse.learning.people.Person;
import com.lighthouse.learning.platform.audit.AuditService;
import com.lighthouse.learning.platform.idempotency.IdempotencyService;
import com.lighthouse.learning.platform.security.AuthenticatedUser;
import com.lighthouse.learning.platform.web.ApiException;
import com.lighthouse.learning.platform.web.PageView;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class PathManagementService {

    private static final String CREATE_SCOPE = "path.create";
    private final IdempotencyService idempotency;
    private final LearningPathRepository paths;
    private final LearningPathModuleRepository modules;
    private final PathAssignmentRepository assignments;
    private final AssignmentScope scope;
    private final CourseService courses;
    private final CompletionEvidence evidence;
    private final AuditService audit;
    private final Clock clock;

    @Transactional(readOnly = true)
    public PageView<PathDefinition> catalogue(AuthenticatedUser user, Person actor, UUID personId, String query, int page, int size) {
        if (personId != null) {
            scope.requireAssignable(user.role(), actor, List.of(personId));
        }
        Page<LearningPath> found = paths.findByPathIdContainingIgnoreCaseOrNameContainingIgnoreCase(query, query,
                PageRequest.of(page, size, Sort.by("name", "pathId")));
        if (found.isEmpty()) return PageView.of(found, List.of());
        List<String> ids = found.map(LearningPath::getPathId).getContent();
        List<LearningPathModule> rows = modules.findByPathIdInOrderBySequence(ids);
        Map<String, List<LearningPathModule>> grouped = rows.stream().collect(Collectors.groupingBy(LearningPathModule::getPathId));
        Map<String, CourseView> catalogue = courses.findAll(courseIds(rows));
        Map<String, PathAssignment> assigned = personId == null ? Map.of() : assignments.findByPersonIdAndPathIdIn(personId, ids)
                .stream().collect(Collectors.toMap(PathAssignment::getPathId, Function.identity()));
        Set<String> completed = assigned.isEmpty() ? Set.of() : evidence.ofPeopleForCourses(List.of(personId), catalogue.keySet())
                .stream().map(CompletionRecord::courseId).collect(Collectors.toSet());
        return PageView.of(found, found.stream().map(path -> definition(path, grouped.getOrDefault(path.getPathId(), List.of()),
                catalogue, assigned.get(path.getPathId()), completed)).toList());
    }

    private static PathDefinition definition(LearningPath path, List<LearningPathModule> rows, Map<String, CourseView> catalogue,
            PathAssignment assignment, Set<String> completed) {
        List<PathDefinition.Module> items = rows.stream().map(row -> {
            CourseView course = catalogue.get(row.getCourseId());
            return new PathDefinition.Module(row.getCourseId(), course == null ? row.getCourseId() : course.title(),
                    row.isMandatory(), course != null && course.active());
        }).toList();
        return new PathDefinition(path.getPathId(), path.getName(), path.getRevision(), items, available(items),
                assignment == null ? null : assignment.getAssignedDate(), assignment == null ? null : assignment.getTargetDate(),
                assignment == null ? null : PathProgress.of(rows, completed).percent());
    }

    private static boolean available(List<PathDefinition.Module> items) {
        return items.stream().anyMatch(PathDefinition.Module::mandatory) && items.stream().allMatch(PathDefinition.Module::active);
    }

    @Transactional
    public PathDefinition create(AuthenticatedUser user, PathCommand command, String key) {
        if (command.revision() != null) throw ApiException.badRequest("A new path cannot have a revision.");
        if (key == null) return save(user, null, command);
        if (!paths.tryLockCreation(CREATE_SCOPE + ":" + user.subject() + ":" + key)) {
            throw ApiException.conflict("This path is already being created.");
        }
        var previous = idempotency.replay(user.subject(), key, CREATE_SCOPE, PathDefinition.class);
        if (previous.isPresent()) {
            PathDefinition path = previous.get();
            var original = path.modules().stream().map(item -> new PathCommand.Module(item.courseId(), item.mandatory())).toList();
            if (!path.title().equals(command.title().strip()) || !original.equals(command.modules())) {
                throw ApiException.conflict("This idempotency key belongs to a different path definition.");
            }
            return path;
        }
        PathDefinition created = save(user, null, command);
        idempotency.remember(user.subject(), key, CREATE_SCOPE, created);
        return created;
    }

    @Transactional
    public PathDefinition edit(AuthenticatedUser user, String id, PathCommand command) {
        return save(user, id, command);
    }

    private PathDefinition save(AuthenticatedUser user, String id, PathCommand command) {
        boolean creating = id == null;
        List<String> ids = command.modules().stream().map(PathCommand.Module::courseId).distinct().toList();
        if (ids.size() != command.modules().size()) throw ApiException.badRequest("Each course can only appear once.");
        if (command.modules().stream().noneMatch(PathCommand.Module::mandatory)) {
            throw ApiException.badRequest("Select at least one mandatory module.");
        }
        Map<String, CourseView> catalogue = courses.findAll(ids);
        if (catalogue.size() != ids.size() || catalogue.values().stream().anyMatch(course -> !course.active())) {
            throw ApiException.conflict("Every module must be an active course.");
        }
        LearningPath path = creating ? paths.save(new LearningPath(nextId("LP"), command.title().strip())) : current(id, command.revision());
        if (!creating) {
            path.rename(command.title().strip());
            path.changed();
        }
        List<LearningPathModule> updated = replaceModules(path.getPathId(), command.modules());
        audit.record(user, creating ? "path.create" : "path.update", "learning_path", path.getPathId(), "success",
                Map.of("modules", String.valueOf(updated.size()), "revision", String.valueOf(path.getRevision())));
        return definition(path, updated, catalogue, null, Set.of());
    }

    private List<LearningPathModule> replaceModules(String id, List<PathCommand.Module> requested) {
        List<LearningPathModule> existing = modules.findByPathIdInOrderBySequence(List.of(id));
        Map<String, LearningPathModule> byCourse = existing.stream()
                .collect(Collectors.toMap(LearningPathModule::getCourseId, Function.identity(), (first, ignored) -> first));
        List<LearningPathModule> updated = new ArrayList<>();
        for (PathCommand.Module item : requested) {
            LearningPathModule row = byCourse.get(item.courseId());
            int number = updated.size() + 1;
            if (row == null) {
                row = new LearningPathModule(id, nextId("LM"), item.courseId(), item.mandatory(), number);
            } else {
                row.redefine(item.courseId(), item.mandatory(), number);
            }
            updated.add(row);
        }
        modules.deleteAll(existing.stream().filter(row -> !updated.contains(row)).toList());
        return modules.saveAll(updated);
    }

    public record Result(String pathId, UUID personId, LocalDate targetDate, boolean created) {
    }

    @Transactional
    public Result assign(AuthenticatedUser user, Person actor, String id, AssignPathCommand command) {
        scope.requireAssignable(user.role(), actor, List.of(command.personId()));
        LocalDate today = LocalDate.now(clock);
        if (command.targetDate().isBefore(today)) throw ApiException.badRequest("The target date cannot be in the past.");
        LearningPath path = current(id, command.revision());
        List<PathAssignment> previous = assignments.findByPersonIdAndPathIdIn(command.personId(), List.of(id));
        if (!previous.isEmpty()) return new Result(id, command.personId(), previous.getFirst().getTargetDate(), false);
        List<LearningPathModule> rows = modules.findByPathIdInOrderBySequence(List.of(id));
        if (!definition(path, rows, courses.findAll(courseIds(rows)), null, Set.of()).available()) {
            throw ApiException.conflict("This learning path is unavailable.");
        }
        PathAssignment assignment = new PathAssignment(nextId("PA"), command.personId(), id, today, command.targetDate(), clock.instant());
        assignments.save(assignment);
        audit.record(user, "path.assign", "learning_path", id, "success",
                Map.of("personId", command.personId().toString(), "targetDate", command.targetDate().toString()));
        return new Result(id, command.personId(), command.targetDate(), true);
    }

    private LearningPath current(String id, Long revision) {
        LearningPath path = paths.findForUpdate(id).orElseThrow(() -> ApiException.notFound("Learning path not found."));
        if (revision == null || revision != path.getRevision()) throw ApiException.conflict("Reload the learning path before continuing.");
        return path;
    }

    private static Set<String> courseIds(Collection<LearningPathModule> rows) {
        return rows.stream().map(LearningPathModule::getCourseId).collect(Collectors.toSet());
    }

    private static String nextId(String prefix) {
        return prefix + "-" + UUID.randomUUID().toString().replace("-", "").substring(0, 16).toUpperCase(Locale.ROOT);
    }
}
