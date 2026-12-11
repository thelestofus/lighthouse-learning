package com.lighthouse.learning.certification;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record CertificationDecisionCommand(@NotNull CertificationVerdict decision, @Size(max = 2000) String comment,
        @NotNull Long expectedVersion) {
}
