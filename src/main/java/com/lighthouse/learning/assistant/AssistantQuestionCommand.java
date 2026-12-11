package com.lighthouse.learning.assistant;

import com.fasterxml.jackson.annotation.JsonInclude;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record AssistantQuestionCommand(@NotBlank @Size(max = 2000) String question, @Size(max = 100) String conversationId) {
}
