package com.lighthouse.learning.compliance;

import com.lighthouse.learning.platform.http.TimeoutRequestFactories;
import java.time.Duration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestClient;

@Configuration
class ComplianceClientConfig {

    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(2);
    private static final Duration READ_TIMEOUT = Duration.ofSeconds(5);

    @Bean
    RestClient complianceRestClient(ComplianceProperties properties) {
        return RestClient.builder()
                .baseUrl(properties.baseUrl())
                .requestFactory(TimeoutRequestFactories.of(CONNECT_TIMEOUT, READ_TIMEOUT))
                .build();
    }
}
