package com.lighthouse.learning.assistant;

import jakarta.validation.constraints.NotBlank;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties("lighthouse.integrations")
public record IntegrationsProperties(@NotBlank String baseUrl, @NotBlank String clientId, @NotBlank String clientSecret) {
}
