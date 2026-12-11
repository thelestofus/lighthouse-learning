package com.lighthouse.learning.dataset;

import java.util.Map;
import java.util.Optional;
import org.springframework.util.StringUtils;

public record DatasetRecord(String naturalKey, int rowNumber, Map<String, String> values) {

    public Optional<String> text(String column) {
        return Optional.ofNullable(values.get(column)).filter(StringUtils::hasText).map(String::strip);
    }
}
