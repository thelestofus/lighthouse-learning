package com.lighthouse.learning.assignment;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record EnrolmentCommand(@NotBlank @Size(max = 40) String courseId) {
}
