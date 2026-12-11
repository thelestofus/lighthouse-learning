package com.lighthouse.learning.request;

import com.lighthouse.learning.platform.security.CurrentUser;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/learning/approvers")
@PreAuthorize("hasRole('TRAINING')")
public class ApproverController {

    private final ApproverService approvers;
    private final CurrentUser currentUser;

    @GetMapping
    ApproversView view() {
        return approvers.view();
    }

    @PutMapping
    ApproversView replace(@Valid @RequestBody ApproversView requested) {
        return approvers.replace(currentUser.require(), requested);
    }
}
