package com.lighthouse.learning.catalog;

import java.math.BigDecimal;

public record CourseView(String id, String title, String description, String provider, String providerContentId, String category,
        BigDecimal durationHours, BigDecimal costEur, boolean active, String url, long version, String cover) {
}
