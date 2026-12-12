package com.lighthouse.learning.assistant;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

record FeedbackCommand(@NotNull @Pattern(regexp = "up|down") String verdict,
        @Pattern(regexp = "wrong_data|misunderstood|incomplete|slow") String reason) {
}
