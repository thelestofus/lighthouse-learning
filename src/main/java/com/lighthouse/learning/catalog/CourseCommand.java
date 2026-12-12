package com.lighthouse.learning.catalog;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import org.springframework.util.StringUtils;

public record CourseCommand(
        @Pattern(regexp = "[A-Za-z0-9._-]{1,40}") String courseId,
        @NotBlank @Size(max = 300) String title,
        @Size(max = 100) String provider,
        @Size(max = 200) String providerContentId,
        @Size(max = 100) String category,
        @DecimalMin("0") @Digits(integer = 6, fraction = 6) BigDecimal durationHours,
        @NotNull @DecimalMin("0") @Digits(integer = 10, fraction = 2) BigDecimal costEur,
        boolean active,
        @Size(max = 2000) String externalUrl,
        @Size(max = 4000) String description,
        Long expectedVersion) {

    @AssertTrue(message = "An active course requires a provider and an external URL")
    boolean isCompleteWhenActive() {
        return !active || (StringUtils.hasText(provider) && StringUtils.hasText(externalUrl));
    }
}
