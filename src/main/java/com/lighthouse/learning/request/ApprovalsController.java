package com.lighthouse.learning.request;

import com.lighthouse.learning.people.CurrentPerson;
import com.lighthouse.learning.platform.security.CurrentUser;
import com.lighthouse.learning.platform.web.PageView;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/learning/approvals")
@PreAuthorize("hasAnyRole('MANAGER', 'TRAINING', 'FINANCE')")
public class ApprovalsController {

    private final RequestQueryService queries;
    private final CurrentUser currentUser;
    private final CurrentPerson currentPerson;

    @GetMapping
    PageView<RequestView> list(@RequestParam(defaultValue = "pending") @Pattern(regexp = "pending|decided") String state,
            @RequestParam(defaultValue = "0") @Min(0) int page, @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return queries.approvals(currentUser.require().role(), currentPerson.require(), "decided".equals(state), page, size);
    }
}
