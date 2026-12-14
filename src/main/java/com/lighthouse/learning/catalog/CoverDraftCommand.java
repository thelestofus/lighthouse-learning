package com.lighthouse.learning.catalog;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.util.StringUtils;

public record CoverDraftCommand(
        @NotBlank @Size(max = 300) String title,
        @NotBlank @Size(max = 100) String provider,
        @NotBlank @Size(max = 4000) String description,
        @Size(max = 100) String category,
        @DecimalMin("0") @Digits(integer = 6, fraction = 6) BigDecimal durationHours) {

    Map<String, Object> toRequest() {
        Map<String, Object> course = new LinkedHashMap<>();
        course.put("title", title.strip());
        course.put("provider", provider.strip());
        course.put("description", description.strip());
        if (StringUtils.hasText(category)) {
            course.put("category", category.strip());
        }
        if (durationHours != null) {
            course.put("durationHours", durationHours);
        }
        return Map.of("course", course);
    }
}
