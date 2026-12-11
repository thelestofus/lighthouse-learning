package com.lighthouse.learning.reminder;

import jakarta.validation.constraints.NotBlank;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties("lighthouse.compliance")
public record ComplianceProperties(@NotBlank String baseUrl) {
}
