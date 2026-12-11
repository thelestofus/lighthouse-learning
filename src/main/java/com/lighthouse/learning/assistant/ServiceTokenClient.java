package com.lighthouse.learning.assistant;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.lighthouse.learning.platform.security.SecurityProperties;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;

@Component
@RequiredArgsConstructor
class ServiceTokenClient {

    private static final Duration RENEW_MARGIN = Duration.ofSeconds(30);
    private static final String TOKEN_PATH = "/protocol/openid-connect/token";

    private final RestClient tokenRestClient;
    private final IntegrationsProperties properties;
    private final SecurityProperties security;
    private final Clock clock;
    private String token;
    private Instant renewAt = Instant.MIN;

    synchronized String bearer() {
        if (!clock.instant().isBefore(renewAt)) {
            refresh();
        }
        return token;
    }

    private void refresh() {
        TokenResponse response = tokenRestClient.post()
                .uri(security.issuer() + TOKEN_PATH)
                .body(credentials())
                .retrieve()
                .body(TokenResponse.class);
        if (response == null || response.accessToken() == null) {
            throw new IllegalStateException("The token endpoint returned no access token");
        }
        token = response.accessToken();
        renewAt = clock.instant().plusSeconds(response.expiresIn()).minus(RENEW_MARGIN);
    }

    private MultiValueMap<String, String> credentials() {
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("grant_type", "client_credentials");
        form.add("client_id", properties.clientId());
        form.add("client_secret", properties.clientSecret());
        return form;
    }

    private record TokenResponse(@JsonProperty("access_token") String accessToken, @JsonProperty("expires_in") long expiresIn) {
    }
}
