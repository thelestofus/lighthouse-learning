package com.lighthouse.learning.admin;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
class AiPrices {

    private static final Pattern ENTRY = Pattern.compile("([^=:\\s]+)=([0-9]+(?:\\.[0-9]+)?):([0-9]+(?:\\.[0-9]+)?):([0-9]+(?:\\.[0-9]+)?)");

    record Price(String model, BigDecimal input, BigDecimal cached, BigDecimal output) {
    }

    private final Map<String, Price> prices;

    AiPrices(@Value("${lighthouse.ai.prices:}") String configured) {
        this.prices = parse(configured);
    }

    static Map<String, Price> parse(String configured) {
        Map<String, Price> parsed = new LinkedHashMap<>();
        if (configured == null || configured.isBlank()) {
            return Map.of();
        }
        String[] entries = configured.split(",", -1);
        for (int index = 0; index < entries.length; index++) {
            Matcher matcher = ENTRY.matcher(entries[index].strip());
            if (!matcher.matches()) {
                throw new IllegalArgumentException("lighthouse.ai.prices entry " + (index + 1) + " must be model=input:cached:output");
            }
            Price price = new Price(matcher.group(1), new BigDecimal(matcher.group(2)), new BigDecimal(matcher.group(3)),
                    new BigDecimal(matcher.group(4)));
            if (parsed.putIfAbsent(price.model(), price) != null) {
                throw new IllegalArgumentException("lighthouse.ai.prices repeats the model " + price.model());
            }
        }
        return Map.copyOf(parsed);
    }

    List<String> models() {
        return prices.keySet().stream().sorted().toList();
    }

    List<Price> all() {
        return prices.values().stream().toList();
    }
}
