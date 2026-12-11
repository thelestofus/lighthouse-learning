package com.lighthouse.learning.access;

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
@RequestMapping("/api/learning/platform-access")
public class PlatformAccessController {

    private final PlatformAccessQueryService queries;
    private final CurrentPerson currentPerson;

    @GetMapping("/mine")
    @PreAuthorize("hasAnyRole('EMPLOYEE', 'MANAGER', 'TRAINING')")
    PersonAccessView mine() {
        return queries.mine(currentPerson.require().personId());
    }

    @GetMapping("/team")
    @PreAuthorize("hasRole('MANAGER')")
    List<PersonAccessView> team() {
        return queries.team(currentPerson.require().personId());
    }

    @GetMapping
    @PreAuthorize("hasRole('TRAINING')")
    PageView<PersonAccessView> all(@RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return queries.all(page, size);
    }
}
