package com.lighthouse.learning.assistant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.lighthouse.learning.request.AbstractRequestIntegrationTest;
import com.lighthouse.learning.support.StubServices;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

class AssistantIntegrationTest extends AbstractRequestIntegrationTest {

    private static final String INVESTIGATIONS = "/internal/ai/investigations";
    private static final String STREAM = INVESTIGATIONS + "/stream";
    private static final String PROGRESS = "{\"type\":\"progress\",\"activity\":\"run_sql\",\"outcome\":\"success\",\"elapsedMs\":120}";
    private static final String ANSWER = "{\"investigationId\":\"inv-1\",\"mode\":\"deterministic\",\"answer\":\"Two courses are due\","
            + "\"evidence\":[],\"dataAsOf\":\"2026-12-10\",\"toolCalls\":[],\"usage\":null}";
    private static final String MODEL_ANSWER = "{\"investigationId\":\"inv-2\",\"mode\":\"model\",\"answer\":\"Three requests wait\","
            + "\"evidence\":[],\"dataAsOf\":\"2026-12-10\",\"toolCalls\":[{\"tool\":\"run_sql\"},{\"tool\":\"run_sql\"}],"
            + "\"usage\":{\"inputTokens\":87170,\"cachedInputTokens\":40000,\"outputTokens\":682,\"reasoningOutputTokens\":120},"
            + "\"route\":{\"tier\":\"standard\",\"model\":\"gpt-test\",\"effort\":\"medium\",\"reasons\":[\"default\"]}}";

    @Test
    void adminPublishesAnExclusiveVersionAndItAppliesToBothQuestionEndpoints() throws Exception {
        String path = "/api/learning/admin/ai/employee";
        RequestPostProcessor admin = asUser("operator", "ROLE_ADMIN");
        int seeded = policyRevision("employee");
        String body = """
                {"revision":%d,"policy":{"enabled":false,"skills":[],"model":"deterministic","prompt":"","tools":[]}}
                """.formatted(seeded);
        try {
            mockMvc.perform(get(path).with(employee())).andExpect(status().isForbidden());
            mockMvc.perform(put(path).with(training()).contentType(MediaType.APPLICATION_JSON).content(body))
                    .andExpect(status().isForbidden());
            mockMvc.perform(put(path).with(admin).contentType(MediaType.APPLICATION_JSON).content(body))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.revisions[0].publishedBy").value("operator"))
                    .andExpect(jsonPath("$.revisions[0].revision").value(seeded + 1));
            mockMvc.perform(put(path).with(admin).contentType(MediaType.APPLICATION_JSON).content(body))
                    .andExpect(status().isConflict());
            ask(employee(), "Question").andExpect(status().isForbidden());
            askStreaming(employee(), "Question").andExpect(status().isForbidden());
            ask(admin, "Question").andExpect(status().isForbidden());
            assertThat(STUBS.received(INVESTIGATIONS)).isEmpty();
            assertThat(STUBS.received(STREAM)).isEmpty();
            assertThat(count("assistant_usage")).isZero();
        } finally {
            jdbc.update("DELETE FROM learning.ai_role_policy WHERE role = 'employee' AND revision > ?", seeded);
        }
    }

    @Test
    void forwardsBothTokensAndTheCorrelationIdAndReturnsTheAnswerUnchanged() throws Exception {
        STUBS.reply(INVESTIGATIONS, 200, ANSWER, Map.of());

        ask(employee(), "What is due soon?")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.investigationId").value("inv-1"))
                .andExpect(jsonPath("$.answer").value("Two courses are due"))
                .andExpect(jsonPath("$.dataAsOf").value("2026-12-10"))
                .andExpect(jsonPath("$.usage").doesNotExist())
                .andExpect(jsonPath("$.route").doesNotExist());

        StubServices.Received forwarded = STUBS.received(INVESTIGATIONS).get(0);
        assertThat(forwarded.header("Authorization")).isEqualTo("Bearer service-token");
        assertThat(forwarded.header("X-User-Authorization")).isEqualTo("Bearer token");
        assertThat(forwarded.header("X-Correlation-Id")).isEqualTo("corr-assistant-1");
        assertThat((String) JsonPath.read(forwarded.body(), "$.question")).isEqualTo("What is due soon?");
        assertThat((Boolean) JsonPath.read(forwarded.body(), "$.policy.enabled")).isTrue();
        Map<String, Object> sections = JsonPath.read(forwarded.body(), "$.policy.sections");
        Map<String, Object> base = basePrompt(1);
        assertThat(sections).containsExactlyInAnyOrderEntriesOf(base);
        assertThat(sections.keySet()).containsExactly("identity", "rules", "actions", "investigation", "catalog", "formatting",
                "follow-ups", "example");
        assertThat(usageRow()).containsEntry("prompt_revision", 1).containsEntry("policy_revision", policyRevision("employee"));
    }

    @Test
    void returnsTheTurnIdOfTheStoredAnswer() throws Exception {
        STUBS.reply(INVESTIGATIONS, 200, ANSWER, Map.of());

        String response = ask(employee(), "What is due soon?").andExpect(status().isOk()).andReturn().getResponse().getContentAsString();

        String turnId = JsonPath.read(response, "$.turnId");
        assertThat(jdbc.queryForObject("SELECT conversation_id FROM learning.assistant_turn WHERE id = ?::uuid", UUID.class, turnId))
                .isEqualTo(UUID.fromString(conversationIdOf(response)));
        assertThat(usageRow()).containsEntry("turn_id", UUID.fromString(turnId));
        assertThat(jdbc.queryForObject("SELECT answer FROM learning.assistant_turn WHERE id = ?::uuid", String.class, turnId))
                .doesNotContain("turnId");
    }

    @Test
    void sendsTheLatestBasePromptAndRecordsItsRevision() throws Exception {
        jdbc.update("INSERT INTO learning.ai_prompt (revision, parts, published_by) SELECT 2, parts || "
                + "'{\"rules\":\"Base rules v2\",\"catalog\":\"\"}'::jsonb, 'operator' FROM learning.ai_prompt WHERE revision = 1");
        STUBS.reply(INVESTIGATIONS, 200, ANSWER, Map.of());

        ask(manager(), "Which requests wait?").andExpect(status().isOk());

        String forwarded = STUBS.received(INVESTIGATIONS).get(0).body();
        assertThat((String) JsonPath.read(forwarded, "$.policy.sections.rules")).isEqualTo("Base rules v2");
        assertThat((String) JsonPath.read(forwarded, "$.policy.sections.catalog")).isEmpty();
        assertThat((String) JsonPath.read(forwarded, "$.policy.sections.identity")).isEqualTo(basePrompt(1).get("identity"));
        assertThat(usageRow()).containsEntry("prompt_revision", 2).containsEntry("policy_revision", policyRevision("manager"))
                .containsEntry("role", "manager");
    }

    @Test
    void persistsTheUsageOfAnAnswerAndKeepsItOutOfTheAnswerAndTheTurn() throws Exception {
        STUBS.reply(INVESTIGATIONS, 200, MODEL_ANSWER, Map.of());

        String response = ask(employee(), "  Which requests are waiting for me and since when?  ")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.answer").value("Three requests wait"))
                .andExpect(jsonPath("$.usage").doesNotExist())
                .andExpect(jsonPath("$.route").doesNotExist())
                .andExpect(jsonPath("$.toolCalls").doesNotExist())
                .andReturn().getResponse().getContentAsString();

        String conversationId = conversationIdOf(response);
        Map<String, Object> turn = jdbc.queryForMap("SELECT id, answer FROM learning.assistant_turn WHERE conversation_id = ?::uuid",
                conversationId);
        assertThat((String) turn.get("answer")).doesNotContain("usage").doesNotContain("route").doesNotContain("inputTokens");
        Map<String, Object> usage = usageRow();
        assertThat(usage).containsEntry("turn_id", turn.get("id"))
                .containsEntry("conversation_id", UUID.fromString(conversationId))
                .containsEntry("role", "employee")
                .containsEntry("mode", "model")
                .containsEntry("tier", "standard")
                .containsEntry("model", "gpt-test")
                .containsEntry("effort", "medium")
                .containsEntry("input_tokens", 87_170L)
                .containsEntry("cached_input_tokens", 40_000L)
                .containsEntry("output_tokens", 682L)
                .containsEntry("reasoning_output_tokens", 120L)
                .containsEntry("tool_calls", 2)
                .containsEntry("outcome", "answered")
                .containsEntry("question_preview", "Which requests are waiting for me and since when?");
        assertThat((Long) usage.get("duration_ms")).isNotNegative();
        assertThat(usage.get("asked_at")).isNotNull();
    }

    @Test
    void recordsTheDeterministicAnswerWithoutModelOrTokens() throws Exception {
        STUBS.reply(INVESTIGATIONS, 200, ANSWER, Map.of());

        ask(employee(), "What is due soon?").andExpect(status().isOk());

        assertThat(usageRow()).containsEntry("mode", "deterministic").containsEntry("model", null).containsEntry("tier", null)
                .containsEntry("input_tokens", null).containsEntry("tool_calls", 0).containsEntry("outcome", "answered");
    }

    @Test
    void recordsThePolicyModelWhenIntegrationsSendsNoRoute() throws Exception {
        STUBS.reply(INVESTIGATIONS, 200, MODEL_ANSWER.substring(0, MODEL_ANSWER.indexOf(",\"route\"")) + "}", Map.of());

        ask(employee(), "Which requests wait?").andExpect(status().isOk());

        assertThat(usageRow()).containsEntry("model", "default").containsEntry("tier", null).containsEntry("effort", null)
                .containsEntry("input_tokens", 87_170L);
    }

    @Test
    void cutsTheQuestionPreviewTo120Characters() throws Exception {
        STUBS.reply(INVESTIGATIONS, 200, ANSWER, Map.of());

        ask(employee(), "q".repeat(500)).andExpect(status().isOk());

        assertThat(usageRow()).containsEntry("question_preview", "q".repeat(120));
    }

    @Test
    void stillAnswersWhenTheUsageCannotBeStored() throws Exception {
        STUBS.reply(INVESTIGATIONS, 200, MODEL_ANSWER, Map.of());
        jdbc.execute("ALTER TABLE learning.assistant_usage ADD CONSTRAINT assistant_usage_reject CHECK (false) NOT VALID");
        try {
            ask(employee(), "Which requests wait?")
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.answer").value("Three requests wait"));
        } finally {
            jdbc.execute("ALTER TABLE learning.assistant_usage DROP CONSTRAINT assistant_usage_reject");
        }
        assertThat(count("assistant_turn")).isEqualTo(1);
        assertThat(count("assistant_usage")).isZero();
    }

    @Test
    void forwardsTheEditedPromptSectionsOfThePublishedPolicy() throws Exception {
        String path = "/api/learning/admin/ai/employee";
        RequestPostProcessor admin = asUser("operator", "ROLE_ADMIN");
        int seeded = policyRevision("employee");
        try {
            mockMvc.perform(get(path).with(admin)).andExpect(status().isOk())
                    .andExpect(jsonPath("$.models[2]").value("auto"))
                    .andExpect(jsonPath("$.revisions[0].policy.sections").doesNotExist());
            mockMvc.perform(put(path).with(admin).contentType(MediaType.APPLICATION_JSON).content(policyWith(seeded, "{\"persona\":\"x\"}")))
                    .andExpect(status().isBadRequest()).andExpect(jsonPath("$.detail").value("Unknown prompt section."));
            mockMvc.perform(put(path).with(admin).contentType(MediaType.APPLICATION_JSON)
                    .content(policyWith(seeded, "{\"identity\":\"%s\"}".formatted("x".repeat(8_001))))).andExpect(status().isBadRequest());
            mockMvc.perform(put(path).with(admin).contentType(MediaType.APPLICATION_JSON)
                            .content(policyWith(seeded, "{\"identity\":\"You are Lighthouse.\",\"example\":\"\"}")))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.revisions[0].policy.model").value("auto"))
                    .andExpect(jsonPath("$.revisions[0].policy.sections.identity").value("You are Lighthouse."))
                    .andExpect(jsonPath("$.revisions[1].policy.sections").doesNotExist());
            STUBS.reply(INVESTIGATIONS, 200, MODEL_ANSWER, Map.of());

            ask(employee(), "Which requests wait?").andExpect(status().isOk());

            String forwarded = STUBS.received(INVESTIGATIONS).get(0).body();
            assertThat((String) JsonPath.read(forwarded, "$.policy.model")).isEqualTo("auto");
            assertThat((String) JsonPath.read(forwarded, "$.policy.sections.identity")).isEqualTo("You are Lighthouse.");
            assertThat((String) JsonPath.read(forwarded, "$.policy.sections.example")).isEmpty();
            assertThat((String) JsonPath.read(forwarded, "$.policy.sections.rules")).isEqualTo(basePrompt(1).get("rules"));
            assertThat((Map<?, ?>) JsonPath.read(forwarded, "$.policy.sections")).hasSize(8);
            assertThat(usageRow()).containsEntry("model", "gpt-test").containsEntry("tier", "standard")
                    .containsEntry("prompt_revision", 1).containsEntry("policy_revision", seeded + 1);
        } finally {
            jdbc.update("DELETE FROM learning.ai_role_policy WHERE role = 'employee' AND revision > ?", seeded);
        }
    }

    @Test
    void mapsAnIntegrationsRateLimitToA429WithRetryAfter() throws Exception {
        STUBS.reply(INVESTIGATIONS, 429, "{}", Map.of("Retry-After", "17"));

        ask(employee(), "Another question")
                .andExpect(status().isTooManyRequests())
                .andExpect(header().string("Retry-After", "17"));

        assertThat(usageRow()).containsEntry("outcome", "rate_limited").containsEntry("input_tokens", null)
                .containsEntry("turn_id", null).containsEntry("model", "default");
    }

    @Test
    void recordsAQuestionIntegrationsRejectsAsRefused() throws Exception {
        STUBS.reply(INVESTIGATIONS, 400, "{}", Map.of());

        ask(employee(), "Invalid one").andExpect(status().isBadRequest());

        assertThat(usageRow()).containsEntry("outcome", "refused");
    }

    @Test
    void recordsAnAnswerIntegrationsMarksAsRefused() throws Exception {
        STUBS.reply(INVESTIGATIONS, 200, ANSWER.replace("\"usage\":null", "\"usage\":null,\"refused\":true"), Map.of());

        ask(employee(), "Out of scope").andExpect(status().isOk());

        assertThat(usageRow()).containsEntry("outcome", "refused");
    }

    @Test
    void mapsAnUnavailableIntegrationsToA503Problem() throws Exception {
        STUBS.reply(INVESTIGATIONS, 500, "{}", Map.of());

        ask(employee(), "Another question")
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.type").value("https://lighthouse.local/problems/assistant-unavailable"));
    }

    @Test
    void rejectsAnEmptyQuestion() throws Exception {
        ask(employee(), " ").andExpect(status().isBadRequest());
    }

    @Test
    void rejectsACallerWithoutToken() throws Exception {
        mockMvc.perform(post("/api/learning/assistant/questions").contentType(MediaType.APPLICATION_JSON)
                .content("{\"question\":\"Hello\"}")).andExpect(status().isUnauthorized());
    }

    @Test
    void createsAConversationOnTheFirstQuestionAndReturnsItsId() throws Exception {
        STUBS.reply(INVESTIGATIONS, 200, ANSWER, Map.of());

        String conversationId = conversationIdOf(ask(employee(), "  What is due soon?  ").andExpect(status().isOk())
                .andExpect(jsonPath("$.toolCalls").doesNotExist()).andReturn().getResponse().getContentAsString());

        assertThat(jdbc.queryForObject("SELECT title FROM learning.assistant_conversation WHERE id = ?::uuid", String.class,
                conversationId)).isEqualTo("What is due soon?");
        assertThat(jdbc.queryForObject("SELECT answer FROM learning.assistant_turn WHERE conversation_id = ?::uuid", String.class,
                conversationId)).doesNotContain("toolCalls").doesNotContain("usage").contains("Two courses are due");
    }

    @Test
    void forwardsTheHistoryOfThePreviousTurnAndAppendsTheNextSequence() throws Exception {
        STUBS.reply(INVESTIGATIONS, 200, ANSWER, Map.of());
        String first = ask(employee(), "What is due soon?").andReturn().getResponse().getContentAsString();
        String conversationId = conversationIdOf(first);

        askInConversation(employee(), "And after that?", conversationId)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.conversationId").value(conversationId));

        String forwarded = STUBS.received(INVESTIGATIONS).get(1).body();
        assertThat((String) JsonPath.read(forwarded, "$.question")).isEqualTo("And after that?");
        assertThat((String) JsonPath.read(forwarded, "$.history[0].answer")).isEqualTo("Two courses are due");
        mockMvc.perform(get("/api/learning/assistant/conversations/" + conversationId).with(employee()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.turns.length()").value(2))
                .andExpect(jsonPath("$.turns[0].id").value((String) JsonPath.read(first, "$.turnId")))
                .andExpect(jsonPath("$.turns[0].sequence").value(1))
                .andExpect(jsonPath("$.turns[0].question").value("What is due soon?"))
                .andExpect(jsonPath("$.turns[0].answer.answer").value("Two courses are due"))
                .andExpect(jsonPath("$.turns[1].sequence").value(2))
                .andExpect(jsonPath("$.turns[1].question").value("And after that?"));
    }

    @Test
    void listsOnlyTheConversationsOfTheCaller() throws Exception {
        STUBS.reply(INVESTIGATIONS, 200, ANSWER, Map.of());
        String own = conversationIdOf(ask(employee(), "Mine").andReturn().getResponse().getContentAsString());
        ask(otherManager(), "Theirs").andExpect(status().isOk());

        mockMvc.perform(get("/api/learning/assistant/conversations?page=0&size=20").with(employee()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalItems").value(1))
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].id").value(own))
                .andExpect(jsonPath("$.items[0].title").value("Mine"));
    }

    @Test
    void theSamePersonCannotReadOrContinueAConversationFromAnotherRole() throws Exception {
        STUBS.reply(INVESTIGATIONS, 200, ANSWER, Map.of());
        String id = conversationIdOf(ask(employee(), "Mine").andReturn().getResponse().getContentAsString());
        RequestPostProcessor reassigned = asUser("employee@example.invalid", "ROLE_MANAGER");
        mockMvc.perform(get("/api/learning/assistant/conversations").with(reassigned))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalItems").value(0));
        mockMvc.perform(get("/api/learning/assistant/conversations/" + id).with(reassigned)).andExpect(status().isNotFound());
        askInConversation(reassigned, "Continue", id).andExpect(status().isNotFound());
    }

    @Test
    void hidesAConversationOfAnotherPerson() throws Exception {
        STUBS.reply(INVESTIGATIONS, 200, ANSWER, Map.of());
        String theirs = conversationIdOf(ask(otherManager(), "Theirs").andReturn().getResponse().getContentAsString());

        mockMvc.perform(get("/api/learning/assistant/conversations/" + theirs).with(employee()))
                .andExpect(status().isNotFound());
        askInConversation(employee(), "Hijack", theirs).andExpect(status().isNotFound());
        assertThat(STUBS.received(INVESTIGATIONS)).hasSize(1);
    }

    @Test
    void rejectsAnUnknownConversationWithoutForwardingTheQuestion() throws Exception {
        STUBS.reply(INVESTIGATIONS, 200, ANSWER, Map.of());

        askInConversation(employee(), "Hello", UUID.randomUUID().toString()).andExpect(status().isNotFound());

        assertThat(STUBS.received(INVESTIGATIONS)).isEmpty();
    }

    @Test
    void storesNoTurnButOneFailedUsageRowWhenIntegrationsFails() throws Exception {
        STUBS.reply(INVESTIGATIONS, 500, "{}", Map.of());

        ask(employee(), "Another question").andExpect(status().isServiceUnavailable());

        assertThat(count("assistant_conversation")).isZero();
        assertThat(count("assistant_turn")).isZero();
        assertThat(usageRow()).containsEntry("outcome", "failed").containsEntry("conversation_id", null)
                .containsEntry("question_preview", "Another question");
    }

    @Test
    void recordsAFailedQuestionInAnExistingConversation() throws Exception {
        STUBS.reply(INVESTIGATIONS, 200, ANSWER, Map.of());
        String conversationId = conversationIdOf(ask(employee(), "First").andReturn().getResponse().getContentAsString());
        STUBS.reply(INVESTIGATIONS, 500, "{}", Map.of());

        askInConversation(employee(), "Second", conversationId).andExpect(status().isServiceUnavailable());

        assertThat(jdbc.queryForMap("SELECT outcome, conversation_id, turn_id FROM learning.assistant_usage WHERE question_preview = 'Second'"))
                .containsEntry("outcome", "failed").containsEntry("conversation_id", UUID.fromString(conversationId))
                .containsEntry("turn_id", null);
        assertThat(count("assistant_usage")).isEqualTo(2);
    }

    @Test
    void rejectsConversationReadsWithoutToken() throws Exception {
        mockMvc.perform(get("/api/learning/assistant/conversations")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/learning/assistant/conversations/" + UUID.randomUUID())).andExpect(status().isUnauthorized());
    }

    @Test
    void cancelsOnlyAsTheAuthenticatedCaller() throws Exception {
        UUID id = UUID.randomUUID();
        String path = INVESTIGATIONS + "/" + id + "/cancel";
        STUBS.reply(path, 200, "{}", Map.of());
        String cancel = "/api/learning/assistant/questions/" + id + "/cancel";
        mockMvc.perform(post(cancel).with(asUser("operator", "ROLE_ADMIN"))).andExpect(status().isForbidden());
        mockMvc.perform(post(cancel).with(employee())).andExpect(status().isNoContent());
        assertThat(STUBS.received(path)).hasSize(1);
        StubServices.Received forwarded = STUBS.received(path).get(0);
        assertThat(forwarded.header("Authorization")).isEqualTo("Bearer service-token");
        assertThat(forwarded.header("X-User-Authorization")).isEqualTo("Bearer token");
    }

    @Test
    void cancellationStopsBeforeStorageAndLeavesTheConversationUsable() throws Exception {
        String answer = "{\"type\":\"answer\"," + ANSWER.substring(1) + "\n";
        STUBS.reply(STREAM, 200, answer, Map.of());
        String id = conversationIdOf(streamed(askStreaming(employee(), "First question")));
        STUBS.reply(STREAM, 200, PROGRESS + "\n{\"type\":\"cancelled\"}\n" + answer, Map.of());
        assertThat(streamed(streamInConversation("Ignore this", id))).doesNotContain("answer", "error");
        assertThat(count("assistant_turn")).isOne();
        assertThat(count("assistant_usage")).isOne();
        STUBS.reply(STREAM, 200, answer, Map.of());
        assertThat(conversationIdOf(streamed(streamInConversation("Next question", id)))).isEqualTo(id);
        assertThat(STUBS.received(STREAM).get(2).body()).contains("First question").doesNotContain("Ignore this");
        assertThat(count("assistant_turn")).isEqualTo(2);
    }

    private ResultActions streamInConversation(String question, String id) throws Exception {
        return mockMvc.perform(post("/api/learning/assistant/questions").with(employee())
                .header("X-Correlation-Id", UUID.randomUUID().toString())
                .header("Accept", "application/x-ndjson, application/json")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"question\":\"%s\",\"conversationId\":\"%s\"}".formatted(question, id)));
    }

    @Test
    void forwardsSpokenModeAndRelaysSpeechSeparatelyFromTheVisibleAnswer() throws Exception {
        String speech = "{\"type\":\"speech\",\"text\":\"Two due.\",\"charts\":[{}],\"toolCalls\":[{}]}";
        STUBS.reply(STREAM, 200, speech + "\n{\"type\":\"answer\"," + ANSWER.substring(1) + "\n", Map.of());
        String[] lines = streamed(mockMvc.perform(post("/api/learning/assistant/questions").with(employee())
                .header("Accept", "application/x-ndjson, application/json")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"question\":\"What's due?\",\"spoken\":true}"))).strip().split("\n");

        assertThat((boolean) JsonPath.read(STUBS.received(STREAM).getFirst().body(), "$.spoken")).isTrue();
        assertThat(lines).hasSize(2);
        assertThat(lines[0]).isEqualTo("{\"type\":\"speech\",\"text\":\"Two due.\"}");
        assertThat(lines[1]).contains("Two courses are due").doesNotContain("Two due.");
    }

    @Test
    void forwardsTextAndChartsButOnlyStoresTheCompletedAnswer() throws Exception {
        String delta = "{\"type\":\"delta\",\"text\":\"Olá 🌊\",\"charts\":[{\"id\":\"c1\"}],\"toolCalls\":[{}],\"usage\":{}}";
        STUBS.reply(STREAM, 200, delta + "\n{\"type\":\"delta\",\"text\":42}\n{\"type\":\"answer\"," + ANSWER.substring(1) + "\n", Map.of());

        String[] lines = streamed(askStreaming(employee(), "What is due soon?")).strip().split("\n");

        assertThat(lines).hasSize(2);
        assertThat(STUBS.received(STREAM).getFirst().body()).doesNotContain("\"spoken\"");
        assertThat((String) JsonPath.read(lines[0], "$.text")).isEqualTo("Olá 🌊");
        assertThat((String) JsonPath.read(lines[0], "$.charts[0].id")).isEqualTo("c1");
        assertThat(lines[0]).doesNotContain("toolCalls", "usage", "turnId");
        String id = JsonPath.read(lines[1], "$.conversationId");
        assertThat(jdbc.queryForObject("SELECT answer FROM learning.assistant_turn WHERE conversation_id = ?::uuid", String.class,
                id)).contains("Two courses are due").doesNotContain("Olá");
    }

    @Test
    void streamsProgressThenTheStoredAnswerWithItsConversation() throws Exception {
        STUBS.reply(STREAM, 200, PROGRESS + "\n" + "{\"type\":\"answer\"," + ANSWER.substring(1) + "\n", Map.of());

        String body = streamed(askStreaming(employee(), "What is due soon?"));

        String[] lines = body.strip().split("\n");
        assertThat(lines).hasSize(2);
        assertThat(lines[0]).isEqualTo("{\"type\":\"progress\",\"activity\":\"run_sql\",\"outcome\":\"success\",\"elapsedMs\":120}");
        assertThat((String) JsonPath.read(lines[1], "$.type")).isEqualTo("answer");
        assertThat((String) JsonPath.read(lines[1], "$.answer")).isEqualTo("Two courses are due");
        assertThat(lines[1]).doesNotContain("toolCalls").doesNotContain("usage");
        String conversationId = JsonPath.read(lines[1], "$.conversationId");
        String turnId = JsonPath.read(lines[1], "$.turnId");
        assertThat(jdbc.queryForObject("SELECT conversation_id FROM learning.assistant_turn WHERE id = ?::uuid", UUID.class, turnId))
                .isEqualTo(UUID.fromString(conversationId));
        assertThat((Map<?, ?>) JsonPath.read(STUBS.received(STREAM).get(0).body(), "$.policy.sections")).hasSize(8);
        assertThat(jdbc.queryForObject("SELECT answer FROM learning.assistant_turn WHERE conversation_id = ?::uuid", String.class,
                conversationId)).doesNotContain("\"type\"").contains("Two courses are due");
        assertThat((String) JsonPath.read(STUBS.received(STREAM).get(0).body(), "$.question")).isEqualTo("What is due soon?");
        assertThat((Boolean) JsonPath.read(STUBS.received(STREAM).get(0).body(), "$.policy.enabled")).isTrue();
        assertThat(STUBS.received(INVESTIGATIONS)).isEmpty();
        assertThat(usageRow()).containsEntry("outcome", "answered").containsEntry("mode", "deterministic")
                .containsEntry("conversation_id", UUID.fromString(conversationId)).containsEntry("turn_id", UUID.fromString(turnId))
                .containsEntry("prompt_revision", 1).containsEntry("policy_revision", policyRevision("employee"));
    }

    @Test
    void streamsAModelAnswerWithoutUsageAndRecordsItOnce() throws Exception {
        STUBS.reply(STREAM, 200, PROGRESS + "\n" + "{\"type\":\"answer\"," + MODEL_ANSWER.substring(1) + "\n", Map.of());

        String body = streamed(askStreaming(employee(), "Which requests wait?"));

        assertThat(body).doesNotContain("usage").doesNotContain("route").doesNotContain("inputTokens").contains("Three requests wait");
        assertThat(usageRow()).containsEntry("outcome", "answered").containsEntry("input_tokens", 87_170L)
                .containsEntry("model", "gpt-test").containsEntry("tool_calls", 2);
    }

    @Test
    void dropsAnyExtraFieldOfAProgressEvent() throws Exception {
        STUBS.reply(STREAM, 200, "{\"type\":\"progress\",\"activity\":\"run_sql\",\"outcome\":\"success\",\"elapsedMs\":5,"
                + "\"sql\":\"select secret\"}\n{\"type\":\"error\",\"status\":502}\n", Map.of());

        String body = streamed(askStreaming(employee(), "What is due soon?"));

        assertThat(body).isEqualTo("{\"type\":\"progress\",\"activity\":\"run_sql\",\"outcome\":\"success\",\"elapsedMs\":5}\n"
                + "{\"type\":\"error\",\"status\":503}\n");
        assertThat(count("assistant_turn")).isZero();
        assertThat(usageRow()).containsEntry("outcome", "failed").containsEntry("input_tokens", null);
    }

    @Test
    void keepsATimeoutAsA504ErrorEventAndStoresNothing() throws Exception {
        STUBS.reply(STREAM, 200, PROGRESS + "\n{\"type\":\"error\",\"status\":504}\n", Map.of());

        String body = streamed(askStreaming(employee(), "Slow"));

        assertThat(body.strip().split("\n")).containsExactly(PROGRESS, "{\"type\":\"error\",\"status\":504}");
        assertThat(count("assistant_conversation")).isZero();
    }

    @Test
    void endsWithA503ErrorWhenTheStreamStopsWithoutAnAnswer() throws Exception {
        STUBS.reply(STREAM, 200, PROGRESS + "\n", Map.of());

        String body = streamed(askStreaming(employee(), "Cut"));

        assertThat(body.strip().split("\n")).endsWith("{\"type\":\"error\",\"status\":503}");
        assertThat(count("assistant_turn")).isZero();
        assertThat(usageRow()).containsEntry("outcome", "failed");
    }

    @Test
    void keepsARateLimitBeforeTheStreamAsA429WithRetryAfter() throws Exception {
        STUBS.reply(STREAM, 429, "{}", Map.of("Retry-After", "17"));

        askStreaming(employee(), "Busy")
                .andExpect(status().isTooManyRequests())
                .andExpect(header().string("Retry-After", "17"));

        assertThat(usageRow()).containsEntry("outcome", "rate_limited").containsEntry("question_preview", "Busy");
    }

    @Test
    void keepsTheUnavailableProblemBeforeTheStream() throws Exception {
        STUBS.reply(STREAM, 500, "{}", Map.of());

        askStreaming(employee(), "Down")
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.type").value("https://lighthouse.local/problems/assistant-unavailable"));

        assertThat(usageRow()).containsEntry("outcome", "failed");
    }

    @Test
    void answersJsonWhenTheCallerAcceptsAnything() throws Exception {
        STUBS.reply(INVESTIGATIONS, 200, ANSWER, Map.of());

        mockMvc.perform(post("/api/learning/assistant/questions").with(employee())
                        .header("Accept", "*/*")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"question\":\"Hello\"}"))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", "application/json"))
                .andExpect(jsonPath("$.answer").value("Two courses are due"));
        assertThat(STUBS.received(STREAM)).isEmpty();
    }

    @Test
    void cutsALongEarlierAnswerToTheLengthIntegrationsAccepts() throws Exception {
        String longAnswer = "x".repeat(9_000);
        STUBS.reply(INVESTIGATIONS, 200, ANSWER.replace("Two courses are due", longAnswer), Map.of());
        String conversationId = conversationIdOf(ask(employee(), "Long one").andReturn().getResponse().getContentAsString());
        STUBS.reply(INVESTIGATIONS, 200, ANSWER, Map.of());

        askInConversation(employee(), "Next", conversationId).andExpect(status().isOk());

        String forwarded = STUBS.received(INVESTIGATIONS).get(1).body();
        assertThat((String) JsonPath.read(forwarded, "$.history[0].answer")).isEqualTo("x".repeat(8_000));
    }

    private Map<String, Object> basePrompt(int revision) {
        return JsonPath.read(jdbc.queryForObject("SELECT parts::text FROM learning.ai_prompt WHERE revision = ?", String.class, revision),
                "$");
    }

    private Map<String, Object> usageRow() {
        return jdbc.queryForMap("SELECT * FROM learning.assistant_usage");
    }

    private int policyRevision(String role) {
        return jdbc.queryForObject("SELECT max(revision) FROM learning.ai_role_policy WHERE role = ?", Integer.class, role);
    }

    private static String policyWith(int revision, String sections) {
        return "{\"revision\":" + revision + ",\"policy\":{\"enabled\":true,\"skills\":[],\"model\":\"auto\",\"prompt\":\"\","
                + "\"tools\":[\"list_views\",\"describe_view\",\"run_sql\",\"get_evidence\"],\"sections\":" + sections + "}}";
    }

    private String streamed(ResultActions started) throws Exception {
        MvcResult result = started.andExpect(request().asyncStarted()).andReturn();
        result.getAsyncResult(5_000);
        return mockMvc.perform(asyncDispatch(result))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", "application/x-ndjson"))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
    }

    @Test
    void forwardsTheScenarioWhenTrainingAsks() throws Exception {
        STUBS.reply(INVESTIGATIONS, 200, ANSWER, Map.of());
        UUID scenarioId = UUID.randomUUID();

        askWithScenario(training(), scenarioId).andExpect(status().isOk());

        String forwarded = STUBS.received(INVESTIGATIONS).get(0).body();
        assertThat((String) JsonPath.read(forwarded, "$.scenarioId")).isEqualTo(scenarioId.toString());
        assertThat((String) JsonPath.read(forwarded, "$.question")).isEqualTo("What if?");
    }

    @Test
    void rejectsAScenarioFromAnyRoleOtherThanTrainingWithoutForwardingIt() throws Exception {
        askWithScenario(employee(), UUID.randomUUID()).andExpect(status().isForbidden());
        askWithScenario(manager(), UUID.randomUUID()).andExpect(status().isForbidden());

        assertThat(STUBS.received(INVESTIGATIONS)).isEmpty();
        assertThat(count("assistant_usage")).isZero();
    }

    @Test
    void forwardsNoScenarioWhenTheQuestionHasNone() throws Exception {
        STUBS.reply(INVESTIGATIONS, 200, ANSWER, Map.of());

        ask(training(), "What is due soon?").andExpect(status().isOk());

        String forwarded = STUBS.received(INVESTIGATIONS).get(0).body();
        assertThat(forwarded).doesNotContain("scenarioId");
    }

    private ResultActions askWithScenario(RequestPostProcessor user, UUID scenarioId) throws Exception {
        return mockMvc.perform(post("/api/learning/assistant/questions").with(user)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"question\":\"What if?\",\"scenarioId\":\"%s\"}".formatted(scenarioId)));
    }

    private ResultActions askStreaming(RequestPostProcessor user, String question) throws Exception {
        return mockMvc.perform(post("/api/learning/assistant/questions").with(user)
                .header("X-Correlation-Id", "corr-assistant-1")
                .header("Accept", "application/x-ndjson")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"question\":\"%s\"}".formatted(question)));
    }

    private static String conversationIdOf(String response) {
        return JsonPath.read(response, "$.conversationId");
    }

    private ResultActions askInConversation(RequestPostProcessor user, String question, String conversationId) throws Exception {
        return mockMvc.perform(post("/api/learning/assistant/questions").with(user)
                .header("X-Correlation-Id", "corr-assistant-1")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"question\":\"%s\",\"conversationId\":\"%s\"}".formatted(question, conversationId)));
    }

    private ResultActions ask(RequestPostProcessor user, String question) throws Exception {
        return mockMvc.perform(post("/api/learning/assistant/questions").with(user)
                .header("X-Correlation-Id", "corr-assistant-1")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"question\":\"%s\"}".formatted(question)));
    }
}
