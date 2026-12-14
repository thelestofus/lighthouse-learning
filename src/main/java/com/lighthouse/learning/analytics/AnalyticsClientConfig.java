package com.lighthouse.learning.analytics;

import com.lighthouse.learning.assistant.IntegrationsProperties;
import com.lighthouse.learning.platform.http.TimeoutRequestFactories;
import java.time.Duration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestClient;

@Configuration
class AnalyticsClientConfig {

    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(2);
    private static final Duration READ_TIMEOUT = Duration.ofSeconds(40);

    @Bean
    RestClient analyticsRestClient(IntegrationsProperties properties) {
        return RestClient.builder()
                .baseUrl(properties.baseUrl())
                .requestFactory(TimeoutRequestFactories.of(CONNECT_TIMEOUT, READ_TIMEOUT))
                .build();
    }
}
