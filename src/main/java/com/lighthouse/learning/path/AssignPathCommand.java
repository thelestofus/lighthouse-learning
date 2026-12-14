package com.lighthouse.learning.path;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import java.time.LocalDate;
import java.util.UUID;

public record AssignPathCommand(@NotNull UUID personId, @NotNull LocalDate targetDate, @NotNull @PositiveOrZero Long revision) {
}
