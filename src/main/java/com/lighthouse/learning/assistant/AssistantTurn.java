package com.lighthouse.learning.assistant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Table(name = "assistant_turn")
public class AssistantTurn {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "conversation_id")
    private UUID conversationId;

    private int sequence;

    private String question;

    private String answer;

    @Column(name = "asked_at")
    private Instant askedAt;

    AssistantTurn(UUID conversationId, int sequence, String question, String answer, Instant askedAt) {
        this.conversationId = conversationId;
        this.sequence = sequence;
        this.question = question;
        this.answer = answer;
        this.askedAt = askedAt;
    }
}
