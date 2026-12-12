package com.lighthouse.learning.assistant;

import java.sql.Timestamp;
import java.time.Clock;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@Slf4j
class AssistantUsageRecorder {

    private static final int PREVIEW_MAX_LENGTH = 120;

    private final JdbcClient jdbc;
    private final Clock clock;

    UsageTracker start(ConversationOwner owner, AssistantQuestionCommand command, String policyModel, int promptRevision,
            int policyRevision) {
        return new UsageTracker(this, clock, command.conversationId(), new UsageContext(owner.role(),
                ConversationStore.cut(command.question().strip(), PREVIEW_MAX_LENGTH), policyModel, promptRevision, policyRevision));
    }

    void write(AssistantUsage usage) {
        AnswerMetrics metrics = usage.metrics();
        try {
            jdbc.sql("""
                    INSERT INTO learning.assistant_usage (id, turn_id, conversation_id, role, asked_at, mode, tier, model, effort,
                        input_tokens, cached_input_tokens, output_tokens, reasoning_output_tokens, tool_calls, duration_ms, outcome,
                        question_preview, prompt_revision, policy_revision)
                    VALUES (:id, :turnId, :conversationId, :role, :askedAt, :mode, :tier, :model, :effort, :inputTokens,
                        :cachedInputTokens, :outputTokens, :reasoningOutputTokens, :toolCalls, :durationMs, :outcome, :questionPreview,
                        :promptRevision, :policyRevision)
                    """)
                    .param("id", UUID.randomUUID())
                    .param("turnId", usage.turnId())
                    .param("conversationId", usage.conversationId())
                    .param("role", usage.context().role())
                    .param("askedAt", Timestamp.from(usage.askedAt()))
                    .param("mode", metrics.mode())
                    .param("tier", metrics.tier())
                    .param("model", metrics.model())
                    .param("effort", metrics.effort())
                    .param("inputTokens", metrics.inputTokens())
                    .param("cachedInputTokens", metrics.cachedInputTokens())
                    .param("outputTokens", metrics.outputTokens())
                    .param("reasoningOutputTokens", metrics.reasoningOutputTokens())
                    .param("toolCalls", metrics.toolCalls())
                    .param("durationMs", usage.durationMs())
                    .param("outcome", usage.outcome().value())
                    .param("questionPreview", usage.context().questionPreview())
                    .param("promptRevision", usage.context().promptRevision())
                    .param("policyRevision", usage.context().policyRevision())
                    .update();
        } catch (DataAccessException exception) {
            log.atWarn()
                    .addKeyValue("operation", "assistant.usage")
                    .addKeyValue("outcome", "failed")
                    .addKeyValue("usageOutcome", usage.outcome().value())
                    .addKeyValue("errorClass", exception.getClass().getName())
                    .log("assistant.usage");
        }
    }
}
