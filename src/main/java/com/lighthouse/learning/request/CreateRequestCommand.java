package com.lighthouse.learning.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CreateRequestCommand(@NotBlank @Size(max = 40) String courseId, @NotBlank @Size(max = 2000) String justification) {
}
