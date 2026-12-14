package com.lighthouse.learning.path;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.util.List;

public record PathCommand(@NotBlank @Size(max = 160) String title,
        @NotEmpty @Size(max = 100) List<@NotNull @Valid Module> modules, @PositiveOrZero Long revision) {

    public record Module(@NotBlank @Size(max = 100) String courseId, @NotNull Boolean mandatory) {
    }
}
