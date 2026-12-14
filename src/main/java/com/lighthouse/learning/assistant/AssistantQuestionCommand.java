package com.lighthouse.learning.assistant;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.UUID;

public record AssistantQuestionCommand(@NotBlank @Size(max = 2000) String question, UUID conversationId, UUID scenarioId, Boolean spoken) {
}
