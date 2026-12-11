package com.lighthouse.learning.assistant;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.JsonNode;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/learning/assistant")
public class AssistantController {

    private final AssistantService assistant;

    @PostMapping("/questions")
    @PreAuthorize("hasAnyRole('EMPLOYEE', 'MANAGER', 'TRAINING', 'FINANCE')")
    JsonNode ask(@AuthenticationPrincipal Jwt token, @Valid @RequestBody AssistantQuestionCommand command) {
        return assistant.ask(token.getTokenValue(), command);
    }
}
