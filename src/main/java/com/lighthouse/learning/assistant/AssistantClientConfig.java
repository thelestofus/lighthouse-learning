package com.lighthouse.learning.assistant;

import com.lighthouse.learning.platform.http.TimeoutRequestFactories;
import java.time.Duration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestClient;

@Configuration
class AssistantClientConfig {

    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(2);
    private static final Duration INVESTIGATION_READ_TIMEOUT = Duration.ofSeconds(250);
    private static final Duration TOKEN_READ_TIMEOUT = Duration.ofSeconds(5);
    private static final Duration ADMIN_READ_TIMEOUT = Duration.ofSeconds(5);

    @Bean
    RestClient integrationsRestClient(IntegrationsProperties properties) {
        return RestClient.builder()
                .baseUrl(properties.baseUrl())
                .requestFactory(TimeoutRequestFactories.of(CONNECT_TIMEOUT, INVESTIGATION_READ_TIMEOUT))
                .build();
    }

    @Bean
    RestClient integrationsAdminRestClient(IntegrationsProperties properties) {
        return RestClient.builder()
                .baseUrl(properties.baseUrl())
                .requestFactory(TimeoutRequestFactories.of(CONNECT_TIMEOUT, ADMIN_READ_TIMEOUT))
                .build();
    }

    @Bean
    RestClient tokenRestClient() {
        return RestClient.builder()
                .requestFactory(TimeoutRequestFactories.of(CONNECT_TIMEOUT, TOKEN_READ_TIMEOUT))
                .build();
    }
}
