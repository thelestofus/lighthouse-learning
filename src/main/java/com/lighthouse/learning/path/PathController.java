package com.lighthouse.learning.path;

import com.lighthouse.learning.people.CurrentPerson;
import com.lighthouse.learning.platform.security.CurrentUser;
import com.lighthouse.learning.platform.web.PageView;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/learning/paths")
public class PathController {

    private final PathQueryService queries;
    private final CurrentPerson currentPerson;
    private final CurrentUser currentUser;
    private final PathManagementService management;

    @GetMapping("/catalogue")
    @PreAuthorize("hasAnyRole('MANAGER', 'TRAINING')")
    PageView<PathDefinition> catalogue(@RequestParam(required = false) UUID personId,
            @RequestParam(defaultValue = "") @Size(max = 160) String q, @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return management.catalogue(currentUser.require(), currentPerson.require(), personId, q.strip(), page, size);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('TRAINING')")
    PathDefinition create(@Valid @RequestBody PathCommand command,
            @RequestHeader(value = "Idempotency-Key", required = false) @Size(min = 8, max = 64) String key) {
        return management.create(currentUser.require(), command, key);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('TRAINING')")
    PathDefinition edit(@PathVariable String id, @Valid @RequestBody PathCommand command) {
        return management.edit(currentUser.require(), id, command);
    }

    @PostMapping("/{id}/assignments")
    @PreAuthorize("hasAnyRole('MANAGER', 'TRAINING')")
    PathManagementService.Result assign(@PathVariable String id, @Valid @RequestBody AssignPathCommand command) {
        return management.assign(currentUser.require(), currentPerson.require(), id, command);
    }

    @GetMapping("/mine")
    @PreAuthorize("hasAnyRole('EMPLOYEE', 'MANAGER', 'TRAINING')")
    List<PathView> mine() {
        return queries.mine(currentPerson.require().personId());
    }

    @GetMapping("/team")
    @PreAuthorize("hasRole('MANAGER')")
    PageView<PathView> team(@RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return queries.team(currentPerson.require().personId(), page, size);
    }

    @GetMapping
    @PreAuthorize("hasRole('TRAINING')")
    PageView<PathView> all(@RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return queries.all(page, size);
    }
}
