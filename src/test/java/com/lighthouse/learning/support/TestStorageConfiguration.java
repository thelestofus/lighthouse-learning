package com.lighthouse.learning.support;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

@TestConfiguration(proxyBeanMethods = false)
public class TestStorageConfiguration {

    @Bean
    @Primary
    InMemoryEvidenceStorage inMemoryEvidenceStorage() {
        return new InMemoryEvidenceStorage();
    }
}
