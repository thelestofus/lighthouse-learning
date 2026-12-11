package com.lighthouse.learning.request;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record DecisionCommand(@NotNull DecisionKind decision, @Size(max = 2000) String comment,
        @NotNull RequestStage expectedStage, @NotNull Long expectedVersion) {
}
