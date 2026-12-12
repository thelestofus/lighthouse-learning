package com.lighthouse.learning.voice;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record IntentOption(@NotNull @Pattern(regexp = "[a-z][0-9]{1,3}") String id, @NotBlank @Size(max = 120) String name) {

    public IntentOption {
        name = name == null ? null : name.strip();
    }
}
