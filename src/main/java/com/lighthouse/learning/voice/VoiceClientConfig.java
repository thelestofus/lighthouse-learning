package com.lighthouse.learning.voice;

import com.lighthouse.learning.assistant.IntegrationsProperties;
import com.lighthouse.learning.platform.http.TimeoutRequestFactories;
import java.time.Duration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestClient;

@Configuration
class VoiceClientConfig {

    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(2);
    private static final Duration TRANSCRIPTION_READ_TIMEOUT = Duration.ofSeconds(20);

    @Bean
    RestClient voiceRestClient(IntegrationsProperties properties) {
        return RestClient.builder()
                .baseUrl(properties.baseUrl())
                .requestFactory(TimeoutRequestFactories.of(CONNECT_TIMEOUT, TRANSCRIPTION_READ_TIMEOUT))
                .build();
    }
}
