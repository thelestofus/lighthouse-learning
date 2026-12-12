package com.lighthouse.learning.admin;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/learning/admin/ai/{role}")
@PreAuthorize("hasRole('ADMIN')")
public class AiPolicyController {
    private final AiPolicies policies;

    record Publication(@NotNull @PositiveOrZero Integer revision, @NotNull @Valid AiPolicy policy) {
    }

    @GetMapping
    AiPolicies.Editor get(@PathVariable String role) {
        return policies.editor(role);
    }

    @PutMapping
    AiPolicies.Editor publish(@PathVariable String role, @Valid @RequestBody Publication publication) {
        return policies.publish(role, publication.revision(), publication.policy());
    }
}
