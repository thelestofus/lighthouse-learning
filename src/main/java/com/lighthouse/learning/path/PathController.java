package com.lighthouse.learning.path;

import com.lighthouse.learning.people.CurrentPerson;
import com.lighthouse.learning.platform.web.PageView;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/learning/paths")
public class PathController {

    private final PathQueryService queries;
    private final CurrentPerson currentPerson;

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
