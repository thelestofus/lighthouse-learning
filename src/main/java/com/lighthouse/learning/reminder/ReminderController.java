package com.lighthouse.learning.reminder;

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
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/learning/reminders")
public class ReminderController {

    private final ReminderService reminders;
    private final ReminderQueryService queries;
    private final CurrentUser currentUser;
    private final CurrentPerson currentPerson;

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('MANAGER')")
    ReminderView send(@AuthenticationPrincipal Jwt token, @Valid @RequestBody ReminderCommand command,
            @RequestHeader("Idempotency-Key") @Size(min = 8, max = 64) String idempotencyKey) {
        return reminders.send(currentUser.require(), currentPerson.require(), token.getTokenValue(), idempotencyKey, command);
    }

    @PostMapping("/overdue")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('MANAGER')")
    OverdueReminderResult sendOverdue(@AuthenticationPrincipal Jwt token, @Valid @RequestBody OverdueReminderCommand command,
            @RequestHeader("Idempotency-Key") @Size(min = 8, max = 64) String idempotencyKey) {
        return reminders.sendOverdue(currentUser.require(), currentPerson.require(), token.getTokenValue(), idempotencyKey, command);
    }

    @GetMapping("/sent")
    @PreAuthorize("hasRole('MANAGER')")
    PageView<ReminderView> sent(@RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return queries.sent(currentPerson.require().personId(), page, size);
    }
}
