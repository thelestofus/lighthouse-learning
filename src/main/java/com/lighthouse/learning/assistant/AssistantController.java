package com.lighthouse.learning.assistant;

import com.lighthouse.learning.people.CurrentPerson;
import com.lighthouse.learning.platform.security.CurrentUser;
import com.lighthouse.learning.platform.web.PageView;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.ResponseBodyEmitter;
import tools.jackson.databind.JsonNode;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/learning/assistant")
public class AssistantController {

    private final AssistantService assistant;
    private final ConversationStore conversations;
    private final AnswerFeedback feedback;
    private final CurrentPerson currentPerson;
    private final CurrentUser currentUser;

    private ConversationOwner owner() {
        return new ConversationOwner(currentPerson.require().personId(), currentUser.require().role().claimValue());
    }

    @PostMapping(value = "/questions", produces = MediaType.APPLICATION_JSON_VALUE)
    @PreAuthorize("hasAnyRole('EMPLOYEE', 'MANAGER', 'TRAINING', 'FINANCE')")
    JsonNode ask(@AuthenticationPrincipal Jwt token, @Valid @RequestBody AssistantQuestionCommand command) {
        return assistant.ask(token.getTokenValue(), owner(), command);
    }

    @PostMapping(value = "/questions", produces = MediaType.APPLICATION_NDJSON_VALUE)
    @PreAuthorize("hasAnyRole('EMPLOYEE', 'MANAGER', 'TRAINING', 'FINANCE')")
    ResponseEntity<ResponseBodyEmitter> askStreaming(@AuthenticationPrincipal Jwt token,
            @Valid @RequestBody AssistantQuestionCommand command) {
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_NDJSON)
                .cacheControl(CacheControl.noStore())
                .header("X-Accel-Buffering", "no")
                .body(assistant.askStreaming(token.getTokenValue(), owner(), command));
    }

    @PostMapping("/questions/{requestId}/cancel")
    @PreAuthorize("hasAnyRole('EMPLOYEE', 'MANAGER', 'TRAINING', 'FINANCE')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void cancel(@AuthenticationPrincipal Jwt token, @PathVariable UUID requestId) {
        assistant.cancel(token.getTokenValue(), requestId);
    }

    @GetMapping("/conversations")
    @PreAuthorize("hasAnyRole('EMPLOYEE', 'MANAGER', 'TRAINING', 'FINANCE')")
    PageView<ConversationSummaryView> list(@RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(50) int size) {
        return conversations.list(owner(), page, size);
    }

    @GetMapping("/conversations/{id}")
    @PreAuthorize("hasAnyRole('EMPLOYEE', 'MANAGER', 'TRAINING', 'FINANCE')")
    ConversationView get(@PathVariable UUID id) {
        return conversations.get(owner(), id);
    }

    @PutMapping("/turns/{turnId}/feedback")
    @PreAuthorize("hasAnyRole('EMPLOYEE', 'MANAGER', 'TRAINING', 'FINANCE')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void rate(@PathVariable UUID turnId, @Valid @RequestBody FeedbackCommand command) {
        feedback.rate(owner(), turnId, command);
    }
}
