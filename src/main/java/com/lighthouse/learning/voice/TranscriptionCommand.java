package com.lighthouse.learning.voice;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record TranscriptionCommand(@NotNull @Pattern(regexp = "en|pt|es|fr|auto") String language, @Size(max = 1000) String vocabulary) {
}
