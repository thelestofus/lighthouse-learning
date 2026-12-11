package com.lighthouse.learning.assistant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.lighthouse.learning.request.AbstractRequestIntegrationTest;
import com.lighthouse.learning.support.StubServices;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

class AssistantIntegrationTest extends AbstractRequestIntegrationTest {

    private static final String INVESTIGATIONS = "/internal/ai/investigations";
    private static final String ANSWER = "{\"investigationId\":\"inv-1\",\"mode\":\"deterministic\",\"answer\":\"Two courses are due\","
            + "\"evidence\":[],\"dataAsOf\":\"2026-12-10\",\"toolCalls\":[],\"usage\":null}";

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
        assertThat(forwarded.body()).isEqualTo("{\"question\":\"What is due soon?\"}");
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

    private ResultActions ask(RequestPostProcessor user, String question) throws Exception {
        return mockMvc.perform(post("/api/learning/assistant/questions").with(user)
                .header("X-Correlation-Id", "corr-assistant-1")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"question\":\"%s\"}".formatted(question)));
    }
}
