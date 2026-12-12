package com.lighthouse.learning.assistant;

import com.lighthouse.learning.platform.web.ApiException;
import java.sql.Timestamp;
import java.time.Clock;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
class AnswerFeedback {

    private static final String DOWN = "down";

    private final JdbcClient jdbc;
    private final Clock clock;

    @Transactional
    public void rate(ConversationOwner owner, UUID turnId, FeedbackCommand command) {
        if (command.reason() != null && !DOWN.equals(command.verdict())) {
            throw ApiException.badRequest("A reason is only accepted with a negative verdict.");
        }
        int updated = jdbc.sql("""
                UPDATE learning.assistant_usage u SET verdict = :verdict, verdict_reason = :reason, verdict_at = :ratedAt
                FROM learning.assistant_turn t JOIN learning.assistant_conversation c ON c.id = t.conversation_id
                WHERE u.turn_id = t.id AND t.id = :turnId AND c.owner_person_id = :personId
                AND (c.owner_role IS NULL OR c.owner_role = :role)
                """)
                .param("verdict", command.verdict())
                .param("reason", command.reason())
                .param("ratedAt", Timestamp.from(clock.instant()))
                .param("turnId", turnId)
                .param("personId", owner.personId())
                .param("role", owner.role())
                .update();
        if (updated == 0) throw ApiException.notFound("Answer not found.");
    }
}
