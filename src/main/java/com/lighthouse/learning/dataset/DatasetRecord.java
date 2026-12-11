package com.lighthouse.learning.dataset;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import org.springframework.util.StringUtils;

public record DatasetRecord(String naturalKey, int rowNumber, Map<String, String> values) {

    public Optional<String> text(String column) {
        return Optional.ofNullable(values.get(column)).filter(StringUtils::hasText).map(String::strip);
    }

    public Optional<LocalDate> date(String column) {
        try {
            return text(column).map(LocalDate::parse);
        } catch (DateTimeParseException exception) {
            return Optional.empty();
        }
    }

    public Optional<BigDecimal> decimal(String column) {
        try {
            return text(column).map(BigDecimal::new);
        } catch (NumberFormatException exception) {
            return Optional.empty();
        }
    }

    public Optional<Integer> integer(String column) {
        try {
            return text(column).map(Integer::parseInt);
        } catch (NumberFormatException exception) {
            return Optional.empty();
        }
    }

    public Optional<Boolean> bool(String column) {
        return text(column).map(value -> value.toLowerCase(Locale.ROOT)).flatMap(value -> switch (value) {
            case "true", "yes", "y", "1" -> Optional.of(true);
            case "false", "no", "n", "0" -> Optional.of(false);
            default -> Optional.empty();
        });
    }
}
