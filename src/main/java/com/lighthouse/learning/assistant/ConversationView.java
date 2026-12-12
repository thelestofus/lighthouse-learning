package com.lighthouse.learning.assistant;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record ConversationView(UUID id, String title, Instant createdAt, Instant updatedAt, List<TurnView> turns) {
}
