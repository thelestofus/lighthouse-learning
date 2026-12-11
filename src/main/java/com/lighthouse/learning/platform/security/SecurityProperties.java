package com.lighthouse.learning.platform.security;

import jakarta.validation.constraints.NotBlank;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties("lighthouse.security")
public record SecurityProperties(@NotBlank String issuer, @NotBlank String jwkSetUri, @NotBlank String audience) {
}
