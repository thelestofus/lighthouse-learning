package com.lighthouse.learning.request;

import com.lighthouse.learning.people.CurrentPerson;
import com.lighthouse.learning.platform.security.CurrentUser;
import com.lighthouse.learning.platform.web.PageView;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/learning/requests")
public class RequestController {

    private final RequestService requests;
    private final RequestQueryService queries;
    private final DecisionService decisions;
    private final CurrentUser currentUser;
    private final CurrentPerson currentPerson;

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('EMPLOYEE', 'MANAGER', 'TRAINING')")
    RequestView create(@AuthenticationPrincipal Jwt token, @Valid @RequestBody CreateRequestCommand command) {
        return requests.create(currentUser.require(), currentPerson.require(), token.getTokenValue(), command);
    }

    @GetMapping("/mine")
    @PreAuthorize("hasAnyRole('EMPLOYEE', 'MANAGER', 'TRAINING')")
    PageView<RequestView> mine(@RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return queries.mine(currentPerson.require().personId(), page, size);
    }

    @GetMapping("/{requestId}")
    @PreAuthorize("hasAnyRole('EMPLOYEE', 'MANAGER', 'TRAINING', 'FINANCE')")
    RequestView get(@PathVariable String requestId) {
        return queries.get(currentUser.require().role(), currentPerson.require(), requestId);
    }

    @PostMapping("/{requestId}/decisions")
    @PreAuthorize("hasAnyRole('MANAGER', 'TRAINING', 'FINANCE')")
    RequestView decide(@PathVariable String requestId, @Valid @RequestBody DecisionCommand command,
            @RequestHeader("Idempotency-Key") @Size(min = 8, max = 64) String idempotencyKey) {
        return decisions.decide(currentUser.require(), currentPerson.require(), requestId, command, idempotencyKey);
    }
}
