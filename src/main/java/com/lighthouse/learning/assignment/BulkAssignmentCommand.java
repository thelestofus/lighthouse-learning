package com.lighthouse.learning.assignment;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public record BulkAssignmentCommand(@NotEmpty @Size(max = 500) List<@NotNull UUID> personIds,
        @NotBlank @Size(max = 100) String courseId, @NotNull AssignmentType type, LocalDate targetDate) {
}
