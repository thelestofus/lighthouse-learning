package com.lighthouse.learning.admin;

import com.fasterxml.jackson.annotation.JsonInclude;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.Map;
import java.util.Set;

public record AiPolicy(@NotNull Boolean enabled, @NotNull Set<@NotBlank String> skills, @NotBlank String model,
        @NotNull @Size(max = 4000) String prompt, @NotNull Set<@NotBlank String> tools,
        @JsonInclude(JsonInclude.Include.NON_EMPTY) Map<@NotBlank String, @NotNull @Size(max = 8000) String> sections) {

    public AiPolicy {
        sections = sections == null ? Map.of() : sections;
    }

    public AiPolicy withSections(Map<String, String> replaced) {
        return new AiPolicy(enabled, skills, model, prompt, tools, replaced);
    }
}
