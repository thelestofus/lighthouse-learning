package com.lighthouse.learning.assistant;

import java.time.Instant;
import java.util.UUID;

public record ConversationSummaryView(UUID id, String title, Instant createdAt, Instant updatedAt) {

    static ConversationSummaryView of(AssistantConversation conversation) {
        return new ConversationSummaryView(conversation.getId(), conversation.getTitle(), conversation.getCreatedAt(),
                conversation.getUpdatedAt());
    }
}
