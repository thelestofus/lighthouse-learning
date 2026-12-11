package com.lighthouse.learning.assignment;

import com.lighthouse.learning.people.CurrentPerson;
import com.lighthouse.learning.platform.security.CurrentUser;
import com.lighthouse.learning.platform.web.PageView;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/learning/assignments")
public class AssignmentController {

    private final AssignmentService assignments;
    private final AssignmentQueryService queries;
    private final CurrentUser currentUser;
    private final CurrentPerson currentPerson;

    @PostMapping("/bulk")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('MANAGER', 'TRAINING')")
    BulkAssignmentResult assign(@Valid @RequestBody BulkAssignmentCommand command) {
        return assignments.assign(currentUser.require(), currentPerson.require(), command);
    }

    @PostMapping("/{assignmentId}/accept")
    @PreAuthorize("hasAnyRole('EMPLOYEE', 'MANAGER', 'TRAINING')")
    AssignmentView accept(@PathVariable String assignmentId) {
        return assignments.accept(currentUser.require(), currentPerson.require(), List.of(assignmentId)).get(0);
    }

    @PostMapping("/accept")
    @PreAuthorize("hasAnyRole('EMPLOYEE', 'MANAGER', 'TRAINING')")
    List<AssignmentView> acceptAll(@Valid @RequestBody AcceptAssignmentsCommand command) {
        return assignments.accept(currentUser.require(), currentPerson.require(), command.assignmentIds());
    }

    @GetMapping("/mine")
    @PreAuthorize("hasAnyRole('EMPLOYEE', 'MANAGER', 'TRAINING')")
    PageView<AssignmentView> mine(@RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return queries.mine(currentPerson.require().personId(), page, size);
    }

    @GetMapping("/team")
    @PreAuthorize("hasRole('MANAGER')")
    PageView<AssignmentView> team(@RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return queries.team(currentPerson.require().personId(), page, size);
    }

    @GetMapping
    @PreAuthorize("hasRole('TRAINING')")
    PageView<AssignmentView> all(@RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return queries.all(page, size);
    }
}
