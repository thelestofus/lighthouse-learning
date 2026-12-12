package com.lighthouse.learning.assignment;

import com.lighthouse.learning.people.CurrentPerson;
import com.lighthouse.learning.platform.security.CurrentUser;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/learning/enrolments")
public class EnrolmentController {

    private final EnrolmentService enrolments;
    private final CurrentUser currentUser;
    private final CurrentPerson currentPerson;

    @PostMapping
    @PreAuthorize("hasAnyRole('EMPLOYEE', 'MANAGER', 'TRAINING')")
    ResponseEntity<AssignmentView> enrol(@AuthenticationPrincipal Jwt token, @Valid @RequestBody EnrolmentCommand command) {
        EnrolmentResult result = enrolments.enrol(currentUser.require(), currentPerson.require(), token.getTokenValue(), command);
        return ResponseEntity.status(result.created() ? HttpStatus.CREATED : HttpStatus.OK).body(result.assignment());
    }
}
