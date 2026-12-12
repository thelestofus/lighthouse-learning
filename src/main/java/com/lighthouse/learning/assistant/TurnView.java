package com.lighthouse.learning.assistant;

import java.time.Instant;
import java.util.UUID;
import tools.jackson.databind.JsonNode;

public record TurnView(UUID id, int sequence, String question, JsonNode answer, Instant askedAt) {
}
