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

    @Test
    void adminPublishesAnExclusiveVersionAndItAppliesToBothQuestionEndpoints() throws Exception {
        String path = "/api/learning/admin/ai/employee";
        RequestPostProcessor admin = asUser("operator", "ROLE_ADMIN");
        String body = """
                {"revision":0,"policy":{"enabled":false,"skills":[],"model":"deterministic","prompt":"","tools":[]}}
                """;
        try {
            mockMvc.perform(get(path).with(employee())).andExpect(status().isForbidden());
            mockMvc.perform(put(path).with(training()).contentType(MediaType.APPLICATION_JSON).content(body))
                    .andExpect(status().isForbidden());
            mockMvc.perform(put(path).with(admin).contentType(MediaType.APPLICATION_JSON).content(body))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.revisions[0].publishedBy").value("operator"))
                    .andExpect(jsonPath("$.revisions[0].revision").value(1));
            mockMvc.perform(put(path).with(admin).contentType(MediaType.APPLICATION_JSON).content(body))
                    .andExpect(status().isConflict());
            ask(employee(), "Question").andExpect(status().isForbidden());
            askStreaming(employee(), "Question").andExpect(status().isForbidden());
            ask(admin, "Question").andExpect(status().isForbidden());
            assertThat(STUBS.received(INVESTIGATIONS)).isEmpty();
            assertThat(STUBS.received(STREAM)).isEmpty();
        } finally {
            jdbc.update("DELETE FROM learning.ai_role_policy WHERE role = 'employee' AND revision > 0");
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
                .andExpect(jsonPath("$.usage").doesNotExist());

        StubServices.Received forwarded = STUBS.received(INVESTIGATIONS).get(0);
        assertThat(forwarded.header("Authorization")).isEqualTo("Bearer service-token");
        assertThat(forwarded.header("X-User-Authorization")).isEqualTo("Bearer token");
        assertThat(forwarded.header("X-Correlation-Id")).isEqualTo("corr-assistant-1");
        assertThat((String) JsonPath.read(forwarded.body(), "$.question")).isEqualTo("What is due soon?");
        assertThat((Boolean) JsonPath.read(forwarded.body(), "$.policy.enabled")).isTrue();
    }

    @Test
    void mapsAnIntegrationsRateLimitToA429WithRetryAfter() throws Exception {
        STUBS.reply(INVESTIGATIONS, 429, "{}", Map.of("Retry-After", "17"));

        ask(employee(), "Another question")
                .andExpect(status().isTooManyRequests())
                .andExpect(header().string("Retry-After", "17"));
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
        String conversationId = conversationIdOf(ask(employee(), "What is due soon?").andReturn().getResponse().getContentAsString());

        askInConversation(employee(), "And after that?", conversationId)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.conversationId").value(conversationId));

        String forwarded = STUBS.received(INVESTIGATIONS).get(1).body();
        assertThat((String) JsonPath.read(forwarded, "$.question")).isEqualTo("And after that?");
        assertThat((String) JsonPath.read(forwarded, "$.history[0].answer")).isEqualTo("Two courses are due");
        mockMvc.perform(get("/api/learning/assistant/conversations/" + conversationId).with(employee()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.turns.length()").value(2))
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
    void storesNothingWhenIntegrationsFails() throws Exception {
        STUBS.reply(INVESTIGATIONS, 500, "{}", Map.of());

        ask(employee(), "Another question").andExpect(status().isServiceUnavailable());

        assertThat(count("assistant_conversation")).isZero();
        assertThat(count("assistant_turn")).isZero();
    }

    @Test
    void rejectsConversationReadsWithoutToken() throws Exception {
        mockMvc.perform(get("/api/learning/assistant/conversations")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/learning/assistant/conversations/" + UUID.randomUUID())).andExpect(status().isUnauthorized());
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
        assertThat(jdbc.queryForObject("SELECT answer FROM learning.assistant_turn WHERE conversation_id = ?::uuid", String.class,
                conversationId)).doesNotContain("\"type\"").contains("Two courses are due");
        assertThat((String) JsonPath.read(STUBS.received(STREAM).get(0).body(), "$.question")).isEqualTo("What is due soon?");
        assertThat((Boolean) JsonPath.read(STUBS.received(STREAM).get(0).body(), "$.policy.enabled")).isTrue();
        assertThat(STUBS.received(INVESTIGATIONS)).isEmpty();
    }

    @Test
    void dropsAnyExtraFieldOfAProgressEvent() throws Exception {
        STUBS.reply(STREAM, 200, "{\"type\":\"progress\",\"activity\":\"run_sql\",\"outcome\":\"success\",\"elapsedMs\":5,"
                + "\"sql\":\"select secret\"}\n{\"type\":\"error\",\"status\":502}\n", Map.of());

        String body = streamed(askStreaming(employee(), "What is due soon?"));

        assertThat(body).isEqualTo("{\"type\":\"progress\",\"activity\":\"run_sql\",\"outcome\":\"success\",\"elapsedMs\":5}\n"
                + "{\"type\":\"error\",\"status\":503}\n");
        assertThat(count("assistant_turn")).isZero();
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
    }

    @Test
    void keepsARateLimitBeforeTheStreamAsA429WithRetryAfter() throws Exception {
        STUBS.reply(STREAM, 429, "{}", Map.of("Retry-After", "17"));

        askStreaming(employee(), "Busy")
                .andExpect(status().isTooManyRequests())
                .andExpect(header().string("Retry-After", "17"));
    }

    @Test
    void keepsTheUnavailableProblemBeforeTheStream() throws Exception {
        STUBS.reply(STREAM, 500, "{}", Map.of());

        askStreaming(employee(), "Down")
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.type").value("https://lighthouse.local/problems/assistant-unavailable"));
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

    private String streamed(ResultActions started) throws Exception {
        MvcResult result = started.andExpect(request().asyncStarted()).andReturn();
        result.getAsyncResult(5_000);
        return mockMvc.perform(asyncDispatch(result))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", "application/x-ndjson"))
                .andReturn().getResponse().getContentAsString();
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
