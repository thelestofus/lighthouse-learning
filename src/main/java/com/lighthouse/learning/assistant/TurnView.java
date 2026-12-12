package com.lighthouse.learning.assistant;

import java.time.Instant;
import tools.jackson.databind.JsonNode;

public record TurnView(int sequence, String question, JsonNode answer, Instant askedAt) {
}
