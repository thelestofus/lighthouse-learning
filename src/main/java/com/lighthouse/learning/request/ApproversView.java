package com.lighthouse.learning.request;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;

public record ApproversView(
        @NotNull @Size(max = 50) List<@NotNull UUID> training,
        @NotNull @Size(max = 50) List<@NotNull UUID> finance) {
}
