package com.lighthouse.learning.platform.storage;

import jakarta.validation.constraints.NotBlank;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties("lighthouse.storage")
public record StorageProperties(@NotBlank String endpoint, @NotBlank String bucket, @NotBlank String region,
        @NotBlank String accessKeyId, @NotBlank String secretAccessKey) {
}
