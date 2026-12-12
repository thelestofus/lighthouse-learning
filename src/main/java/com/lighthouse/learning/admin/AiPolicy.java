package com.lighthouse.learning.admin;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.Set;

public record AiPolicy(@NotNull Boolean enabled, @NotNull Set<@NotBlank String> skills, @NotBlank String model,
        @NotNull @Size(max = 4000) String prompt, @NotNull Set<@NotBlank String> tools) {
}
