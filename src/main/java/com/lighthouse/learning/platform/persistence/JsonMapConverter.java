package com.lighthouse.learning.platform.persistence;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;
import org.springframework.boot.json.JsonParserFactory;
import org.springframework.boot.json.JsonWriter;

@Converter
public class JsonMapConverter implements AttributeConverter<Map<String, String>, String> {

    private static final JsonWriter<Map<String, String>> WRITER = JsonWriter.standard();

    @Override
    public String convertToDatabaseColumn(Map<String, String> attribute) {
        return WRITER.writeToString(attribute == null ? Map.of() : new TreeMap<>(attribute));
    }

    @Override
    public Map<String, String> convertToEntityAttribute(String column) {
        if (column == null || column.isBlank()) {
            return Map.of();
        }
        return JsonParserFactory.getJsonParser().parseMap(column).entrySet().stream()
                .collect(Collectors.toMap(Map.Entry::getKey, entry -> String.valueOf(entry.getValue()), (left, right) -> left,
                        TreeMap::new));
    }
}
