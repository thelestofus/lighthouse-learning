package com.lighthouse.learning.admin;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.lighthouse.learning.support.AbstractIntegrationTest;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

class AiAdminIntegrationTest extends AbstractIntegrationTest {

    private static final String USAGE = "/api/learning/admin/ai/usage";
    private static final String SECTIONS = "/api/learning/admin/ai/prompt-sections";
    private static final String UPSTREAM_SECTIONS = "/internal/ai/prompt-sections";
    private static final String ROUTES = "/api/learning/admin/ai/routes";
    private static final String UPSTREAM_ROUTES = "/internal/ai/routes";

    @Test
    void createsTheUsageTableWithItsAskedAtIndex() {
        assertThat(jdbc.queryForObject("SELECT indexdef FROM pg_indexes WHERE schemaname = 'learning' AND indexname = ?",
                String.class, "assistant_usage_asked_at_idx")).endsWith("USING btree (asked_at)");
        assertThat(jdbc.queryForList("SELECT column_name FROM information_schema.columns WHERE table_schema = 'learning' "
                + "AND table_name = 'assistant_usage' ORDER BY ordinal_position", String.class)).containsExactly("id", "turn_id",
                "conversation_id", "role", "asked_at", "mode", "tier", "model", "effort", "input_tokens", "cached_input_tokens",
                "output_tokens", "reasoning_output_tokens", "tool_calls", "duration_ms", "outcome", "question_preview", "prompt_revision",
                "policy_revision", "verdict", "verdict_reason", "verdict_at");
        assertThat(jdbc.queryForObject("SELECT indexdef FROM pg_indexes WHERE schemaname = 'learning' AND indexname = ?",
                String.class, "assistant_usage_turn_idx")).isEqualTo(
                "CREATE UNIQUE INDEX assistant_usage_turn_idx ON learning.assistant_usage USING btree (turn_id) WHERE (turn_id IS NOT NULL)");
    }

    @Test
    void reportsTotalsGroupsDailySeriesAndTheMostExpensiveQuestions() throws Exception {
        usage("2026-12-01T10:00:00Z", "employee", "light", "gpt-mini", 100_000L, 40_000L, 2_000L, 500L, 1_000, "answered", "Q1");
        usage("2026-12-01T11:00:00Z", "manager", "deep", "gpt-test", 200_000L, 100_000L, 4_000L, 1_000L, 3_000, "answered", "Q2");
        usage("2026-12-02T09:00:00Z", "employee", "deterministic", null, null, null, null, null, 5, "answered", "Q3");
        usage("2026-12-02T10:00:00Z", "employee", null, null, null, null, null, null, 200, "failed", "Q4");
        usage("2026-11-30T23:59:59Z", "employee", "light", "gpt-mini", 9L, 0L, 9L, 0L, 1, "answered", "before");
        usage("2026-12-03T00:00:00Z", "employee", "light", "gpt-mini", 9L, 0L, 9L, 0L, 1, "answered", "after");

        mockMvc.perform(get(USAGE).param("from", "2026-12-01").param("to", "2026-12-02").with(admin()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.from").value("2026-12-01"))
                .andExpect(jsonPath("$.to").value("2026-12-02"))
                .andExpect(jsonPath("$.pricesConfigured.length()").value(2))
                .andExpect(jsonPath("$.pricesConfigured[0]").value("gpt-mini"))
                .andExpect(jsonPath("$.pricesConfigured[1]").value("gpt-test"))
                .andExpect(jsonPath("$.totals.questions").value(4))
                .andExpect(jsonPath("$.totals.inputTokens").value(300_000))
                .andExpect(jsonPath("$.totals.cachedInputTokens").value(140_000))
                .andExpect(jsonPath("$.totals.outputTokens").value(6_000))
                .andExpect(jsonPath("$.totals.reasoningOutputTokens").value(1_500))
                .andExpect(jsonPath("$.totals.costUsd").value(0.1975))
                .andExpect(jsonPath("$.totals.medianDurationMs").value(1_000))
                .andExpect(jsonPath("$.totals.p95DurationMs").value(2_800))
                .andExpect(jsonPath("$.totals.cacheHitRate").value(0.4667))
                .andExpect(jsonPath("$.byModel.length()").value(3))
                .andExpect(jsonPath("$.byModel[0].key").doesNotExist())
                .andExpect(jsonPath("$.byModel[0].questions").value(2))
                .andExpect(jsonPath("$.byModel[0].costUsd").value(0.0))
                .andExpect(jsonPath("$.byModel[1].key").value("gpt-mini"))
                .andExpect(jsonPath("$.byModel[1].inputTokens").value(100_000))
                .andExpect(jsonPath("$.byModel[1].cachedInputTokens").value(40_000))
                .andExpect(jsonPath("$.byModel[1].outputTokens").value(2_000))
                .andExpect(jsonPath("$.byModel[1].reasoningOutputTokens").value(500))
                .andExpect(jsonPath("$.byModel[1].costUsd").value(0.02))
                .andExpect(jsonPath("$.byModel[2].key").value("gpt-test"))
                .andExpect(jsonPath("$.byModel[2].costUsd").value(0.1775))
                .andExpect(jsonPath("$.byTier.length()").value(4))
                .andExpect(jsonPath("$.byTier[0].key").value("deep"))
                .andExpect(jsonPath("$.byTier[1].key").value("deterministic"))
                .andExpect(jsonPath("$.byTier[2].key").value("light"))
                .andExpect(jsonPath("$.byTier[3].questions").value(1))
                .andExpect(jsonPath("$.byRole.length()").value(2))
                .andExpect(jsonPath("$.byRole[0].key").value("employee"))
                .andExpect(jsonPath("$.byRole[0].questions").value(3))
                .andExpect(jsonPath("$.byRole[0].costUsd").value(0.02))
                .andExpect(jsonPath("$.byRole[1].key").value("manager"))
                .andExpect(jsonPath("$.byRole[1].costUsd").value(0.1775))
                .andExpect(jsonPath("$.daily.length()").value(2))
                .andExpect(jsonPath("$.daily[0].date").value("2026-12-01"))
                .andExpect(jsonPath("$.daily[0].questions").value(2))
                .andExpect(jsonPath("$.daily[0].inputTokens").value(300_000))
                .andExpect(jsonPath("$.daily[0].outputTokens").value(6_000))
                .andExpect(jsonPath("$.daily[0].costUsd").value(0.1975))
                .andExpect(jsonPath("$.daily[1].date").value("2026-12-02"))
                .andExpect(jsonPath("$.daily[1].questions").value(2))
                .andExpect(jsonPath("$.daily[1].inputTokens").value(0))
                .andExpect(jsonPath("$.daily[1].costUsd").value(0.0))
                .andExpect(jsonPath("$.topQuestions.length()").value(4))
                .andExpect(jsonPath("$.topQuestions[0].questionPreview").value("Q2"))
                .andExpect(jsonPath("$.topQuestions[0].askedAt").value("2026-12-01T11:00:00Z"))
                .andExpect(jsonPath("$.topQuestions[0].role").value("manager"))
                .andExpect(jsonPath("$.topQuestions[0].tier").value("deep"))
                .andExpect(jsonPath("$.topQuestions[0].model").value("gpt-test"))
                .andExpect(jsonPath("$.topQuestions[0].inputTokens").value(200_000))
                .andExpect(jsonPath("$.topQuestions[0].outputTokens").value(4_000))
                .andExpect(jsonPath("$.topQuestions[0].costUsd").value(0.1775))
                .andExpect(jsonPath("$.topQuestions[1].questionPreview").value("Q1"))
                .andExpect(jsonPath("$.topQuestions[2].questionPreview").value("Q4"))
                .andExpect(jsonPath("$.topQuestions[2].inputTokens").doesNotExist())
                .andExpect(jsonPath("$.topQuestions[3].questionPreview").value("Q3"));
    }

    @Test
    void leavesTheCostEmptyWhenAModelWithTokensHasNoPrice() throws Exception {
        usage("2026-12-01T10:00:00Z", "employee", null, "default", 1_000L, 0L, 100L, 0L, 900, "answered", "Unpriced");
        usage("2026-12-01T11:00:00Z", "employee", "light", "gpt-mini", 1_000_000L, 0L, 0L, 0L, 1_100, "answered", "Priced");

        mockMvc.perform(get(USAGE).param("from", "2026-12-01").param("to", "2026-12-01").with(admin()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totals.costUsd").doesNotExist())
                .andExpect(jsonPath("$.totals.medianDurationMs").value(1_000))
                .andExpect(jsonPath("$.byModel[0].key").value("default"))
                .andExpect(jsonPath("$.byModel[0].costUsd").doesNotExist())
                .andExpect(jsonPath("$.byModel[1].key").value("gpt-mini"))
                .andExpect(jsonPath("$.byModel[1].costUsd").value(0.25))
                .andExpect(jsonPath("$.daily[0].costUsd").doesNotExist())
                .andExpect(jsonPath("$.topQuestions[0].questionPreview").value("Priced"))
                .andExpect(jsonPath("$.topQuestions[1].questionPreview").value("Unpriced"))
                .andExpect(jsonPath("$.topQuestions[1].costUsd").doesNotExist());
    }

    @Test
    void returnsAnEmptyReportForAQuietRange() throws Exception {
        mockMvc.perform(get(USAGE).param("from", "2026-10-01").param("to", "2026-12-31").with(admin()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totals.questions").value(0))
                .andExpect(jsonPath("$.totals.costUsd").value(0.0))
                .andExpect(jsonPath("$.totals.medianDurationMs").doesNotExist())
                .andExpect(jsonPath("$.totals.cacheHitRate").doesNotExist())
                .andExpect(jsonPath("$.daily.length()").value(92))
                .andExpect(jsonPath("$.byModel.length()").value(0))
                .andExpect(jsonPath("$.topQuestions.length()").value(0));
    }

    @Test
    void rejectsAnInvalidRange() throws Exception {
        mockMvc.perform(get(USAGE).param("from", "2026-12-02").param("to", "2026-12-01").with(admin()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("The start date must not be after the end date."));
        mockMvc.perform(get(USAGE).param("from", "2026-10-01").param("to", "2027-01-01").with(admin()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("The range must not exceed 92 days."));
        mockMvc.perform(get(USAGE).param("from", "2026-12-01").with(admin())).andExpect(status().isBadRequest());
        mockMvc.perform(get(USAGE).param("from", "01/12/2026").param("to", "2026-12-02").with(admin()))
                .andExpect(status().isBadRequest());
    }

    @Test
    void restrictsBothEndpointsToAdmins() throws Exception {
        STUBS.reply(UPSTREAM_SECTIONS, 200, "[]", Map.of());
        mockMvc.perform(get(USAGE).param("from", "2026-12-01").param("to", "2026-12-01")).andExpect(status().isUnauthorized());
        mockMvc.perform(get(USAGE).param("from", "2026-12-01").param("to", "2026-12-01").with(asUser("e@example.invalid", "ROLE_EMPLOYEE")))
                .andExpect(status().isForbidden());
        mockMvc.perform(get(USAGE).param("from", "2026-12-01").param("to", "2026-12-01").with(asUser("t@example.invalid", "ROLE_TRAINING")))
                .andExpect(status().isForbidden());
        mockMvc.perform(get(SECTIONS)).andExpect(status().isUnauthorized());
        mockMvc.perform(get(SECTIONS).with(asUser("m@example.invalid", "ROLE_MANAGER"))).andExpect(status().isForbidden());
        mockMvc.perform(get(ROUTES)).andExpect(status().isUnauthorized());
        mockMvc.perform(get(ROUTES).with(asUser("f@example.invalid", "ROLE_FINANCE"))).andExpect(status().isForbidden());
        assertThat(STUBS.received(UPSTREAM_SECTIONS)).isEmpty();
        assertThat(STUBS.received(UPSTREAM_ROUTES)).isEmpty();
    }

    @Test
    void relaysThePromptSectionsWithTheLatestBasePromptTextAsDefault() throws Exception {
        STUBS.reply(UPSTREAM_SECTIONS, 200, """
                [{"key":"identity","title":"Identity","condition":"always","defaultText":"Upstream text","extra":1},
                 {"key":"actions","title":"Actions","condition":"action tools"}]
                """, Map.of());
        jdbc.update("INSERT INTO learning.ai_prompt (revision, parts, published_by) SELECT 2, parts || "
                + "'{\"identity\":\"Edited identity\"}'::jsonb, 'operator' FROM learning.ai_prompt WHERE revision = 1");
        String seededActions = jdbc.queryForObject("SELECT parts ->> 'actions' FROM learning.ai_prompt WHERE revision = 1", String.class);

        mockMvc.perform(get(SECTIONS).with(admin()).header("X-Correlation-Id", "corr-sections-1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].key").value("identity"))
                .andExpect(jsonPath("$[0].title").value("Identity"))
                .andExpect(jsonPath("$[0].condition").value("always"))
                .andExpect(jsonPath("$[0].defaultText").value("Edited identity"))
                .andExpect(jsonPath("$[0].extra").doesNotExist())
                .andExpect(jsonPath("$[1].key").value("actions"))
                .andExpect(jsonPath("$[1].defaultText").value(seededActions));

        assertThat(STUBS.received(UPSTREAM_SECTIONS)).hasSize(1);
        assertThat(STUBS.received(UPSTREAM_SECTIONS).get(0).header("Authorization")).isEqualTo("Bearer service-token");
        assertThat(STUBS.received(UPSTREAM_SECTIONS).get(0).header("X-Correlation-Id")).isEqualTo("corr-sections-1");
    }

    @Test
    void mapsAFailingUpstreamToTheUnavailableProblem() throws Exception {
        STUBS.reply(UPSTREAM_SECTIONS, 500, "{}", Map.of());

        mockMvc.perform(get(SECTIONS).with(admin()))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.type").value("https://lighthouse.local/problems/assistant-unavailable"))
                .andExpect(jsonPath("$.detail").value("The prompt sections are not available right now."));
    }

    @Test
    void relaysTheConfiguredRoutesWithTheServiceToken() throws Exception {
        STUBS.reply(UPSTREAM_ROUTES, 200, """
                [{"tier":"light","model":"gpt-6.1-terra","effort":"low"},{"tier":"standard","model":"gpt-6.2-sol","effort":"medium"},
                 {"tier":"deep","model":"gpt-6.2-astra","effort":"high","extra":true}]
                """, Map.of());

        mockMvc.perform(get(ROUTES).with(admin()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(3))
                .andExpect(jsonPath("$[0].tier").value("light"))
                .andExpect(jsonPath("$[0].model").value("gpt-6.1-terra"))
                .andExpect(jsonPath("$[0].effort").value("low"))
                .andExpect(jsonPath("$[2].tier").value("deep"))
                .andExpect(jsonPath("$[2].extra").doesNotExist());

        assertThat(STUBS.received(UPSTREAM_ROUTES).get(0).header("Authorization")).isEqualTo("Bearer service-token");
    }

    @Test
    void mapsFailingRoutesUpstreamToTheUnavailableProblem() throws Exception {
        STUBS.reply(UPSTREAM_ROUTES, 502, "{}", Map.of());

        mockMvc.perform(get(ROUTES).with(admin()))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.type").value("https://lighthouse.local/problems/assistant-unavailable"))
                .andExpect(jsonPath("$.detail").value("The model routes are not available right now."));
    }

    private static RequestPostProcessor admin() {
        return asUser("operator", "ROLE_ADMIN");
    }

    private void usage(String askedAt, String role, String tier, String model, Long input, Long cached, Long output, Long reasoning,
            long durationMs, String outcome, String preview) {
        jdbc.update("""
                INSERT INTO learning.assistant_usage (id, role, asked_at, mode, tier, model, input_tokens, cached_input_tokens,
                    output_tokens, reasoning_output_tokens, tool_calls, duration_ms, outcome, question_preview)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, UUID.randomUUID(), role, Timestamp.from(Instant.parse(askedAt)), model == null ? "deterministic" : "model", tier,
                model, input, cached, output, reasoning, 0, durationMs, outcome, preview);
    }
}
