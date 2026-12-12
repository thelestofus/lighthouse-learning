package com.lighthouse.learning.voice;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record SpeechCommand(@NotBlank @Size(max = 600) String text, @NotNull @Pattern(regexp = "en|pt") String language) {

    public SpeechCommand {
        text = text == null ? null : text.strip();
    }
}
