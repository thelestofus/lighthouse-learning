package com.lighthouse.learning.platform.messaging;

import java.time.Instant;
import java.util.UUID;
import tools.jackson.databind.JsonNode;

public record EventEnvelope(UUID eventId, String eventType, int schemaVersion, Instant occurredAt, String producer,
        String correlationId, JsonNode payload) {
}
