package com.lighthouse.learning.support;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageBuilder;
import org.springframework.amqp.core.MessageProperties;
import tools.jackson.databind.json.JsonMapper;

public final class TestEvents {

    private static final JsonMapper MAPPER = JsonMapper.builder().build();

    private TestEvents() {
    }

    public static Message datasetImported(UUID eventId, String datasetType, boolean initialLoad, List<Map<String, String>> rows) {
        List<Map<String, Object>> records = new ArrayList<>();
        for (int index = 0; index < rows.size(); index++) {
            records.add(Map.of("naturalKey", "row-" + index, "rowNumber", index + 2, "values", rows.get(index)));
        }
        String payload = MAPPER.writeValueAsString(Map.of("batchId", UUID.randomUUID().toString(), "fileId",
                UUID.randomUUID().toString(), "fileName", "synthetic.csv", "datasetType", datasetType,
                "initialLoad", initialLoad, "records", records));
        return complianceEvent(eventId, "compliance.dataset.imported", Instant.now(), payload);
    }

    public static Message complianceEvent(UUID eventId, String eventType, Instant occurredAt, String payloadJson) {
        String body = """
                {"eventId":"%s","eventType":"%s","schemaVersion":1,"occurredAt":"%s","producer":"compliance",\
                "correlationId":"corr-%s","payload":%s}"""
                .formatted(eventId, eventType, occurredAt, eventId.toString().substring(0, 8), payloadJson);
        return raw(body, eventId);
    }

    public static Message raw(String body, UUID eventId) {
        return MessageBuilder.withBody(body.getBytes(StandardCharsets.UTF_8))
                .setMessageId(eventId.toString())
                .setContentType(MessageProperties.CONTENT_TYPE_JSON)
                .build();
    }

    public static String peoplePayload(UUID runId, UUID managerId, UUID employeeId, String employeeName) {
        return """
                {"runId":"%s","referenceDate":"2026-12-01","people":[
                {"personId":"%s","emailKey":"manager@example.invalid","displayName":"Manager One","active":true,\
                "category":"Senior","primaryBu":"BU1","managerPersonId":null},
                {"personId":"%s","emailKey":"employee@example.invalid","displayName":"%s","active":true,\
                "category":"Junior","primaryBu":"BU1","managerPersonId":"%s"}]}"""
                .formatted(runId, managerId, employeeId, employeeName, managerId);
    }
}
