package com.lighthouse.learning.assistant;

import jakarta.validation.constraints.NotBlank;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.util.StringUtils;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties("lighthouse.integrations")
public record IntegrationsProperties(@NotBlank String baseUrl, @NotBlank String clientId, @NotBlank String clientSecret, String tokenUri) {

    private static final String TOKEN_PATH = "/protocol/openid-connect/token";

    String tokenEndpoint(String issuer) {
        return StringUtils.hasText(tokenUri) ? tokenUri : issuer + TOKEN_PATH;
    }
}
