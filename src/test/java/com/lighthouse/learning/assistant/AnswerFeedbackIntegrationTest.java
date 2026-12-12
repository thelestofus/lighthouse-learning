package com.lighthouse.learning.assistant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.lighthouse.learning.request.AbstractRequestIntegrationTest;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

class AnswerFeedbackIntegrationTest extends AbstractRequestIntegrationTest {

    private static final String INVESTIGATIONS = "/internal/ai/investigations";
    private static final String ANSWER = "{\"investigationId\":\"inv-1\",\"mode\":\"deterministic\",\"answer\":\"Two courses are due\","
            + "\"evidence\":[],\"dataAsOf\":\"2026-12-10\",\"toolCalls\":[],\"usage\":null}";

    @Test
    void storesTheVerdictOfTheOwnTurn() throws Exception {
        String turnId = askedTurn(employee());

        rate(employee(), turnId, "{\"verdict\":\"up\"}").andExpect(status().isNoContent());

        Map<String, Object> usage = usage(turnId);
        assertThat(usage).containsEntry("verdict", "up").containsEntry("verdict_reason", null);
        assertThat(usage.get("verdict_at")).isNotNull();
    }

    @Test
    void overwritesTheVerdictWhenTheTurnIsRatedAgain() throws Exception {
        String turnId = askedTurn(employee());
        rate(employee(), turnId, "{\"verdict\":\"up\"}").andExpect(status().isNoContent());
        jdbc.update("UPDATE learning.assistant_usage SET verdict_at = ? WHERE turn_id = ?::uuid",
                Timestamp.from(Instant.parse("2026-01-01T00:00:00Z")), turnId);

        rate(employee(), turnId, "{\"verdict\":\"down\",\"reason\":\"incomplete\"}").andExpect(status().isNoContent());
        rate(employee(), turnId, "{\"verdict\":\"down\",\"reason\":\"incomplete\"}").andExpect(status().isNoContent());

        Map<String, Object> usage = usage(turnId);
        assertThat(usage).containsEntry("verdict", "down").containsEntry("verdict_reason", "incomplete");
        assertThat(((Timestamp) usage.get("verdict_at")).toInstant()).isAfter(Instant.parse("2026-01-01T00:00:00Z"));

        rate(employee(), turnId, "{\"verdict\":\"down\"}").andExpect(status().isNoContent());
        assertThat(usage(turnId)).containsEntry("verdict", "down").containsEntry("verdict_reason", null);
        assertThat(count("assistant_usage")).isEqualTo(1);
    }

    @Test
    void hidesTheTurnOfAnotherPersonOrRole() throws Exception {
        String turnId = askedTurn(otherManager());

        rate(employee(), turnId, "{\"verdict\":\"down\",\"reason\":\"wrong_data\"}").andExpect(status().isNotFound());
        rate(asUser("other.manager@example.invalid", "ROLE_TRAINING"), turnId, "{\"verdict\":\"up\"}")
                .andExpect(status().isNotFound());

        assertThat(usage(turnId)).containsEntry("verdict", null).containsEntry("verdict_at", null);
    }

    @Test
    void answersNotFoundForAnUnknownTurn() throws Exception {
        rate(employee(), UUID.randomUUID().toString(), "{\"verdict\":\"up\"}").andExpect(status().isNotFound());
    }

    @Test
    void rejectsAReasonWithAPositiveVerdict() throws Exception {
        String turnId = askedTurn(employee());

        rate(employee(), turnId, "{\"verdict\":\"up\",\"reason\":\"slow\"}").andExpect(status().isBadRequest());

        assertThat(usage(turnId)).containsEntry("verdict", null);
    }

    @Test
    void rejectsAnInvalidVerdictOrReason() throws Exception {
        String turnId = askedTurn(employee());

        rate(employee(), turnId, "{\"verdict\":\"meh\"}").andExpect(status().isBadRequest());
        rate(employee(), turnId, "{}").andExpect(status().isBadRequest());
        rate(employee(), turnId, "{\"verdict\":\"down\",\"reason\":\"rude\"}").andExpect(status().isBadRequest());
        rate(employee(), "not-a-uuid", "{\"verdict\":\"up\"}").andExpect(status().isBadRequest());

        assertThat(usage(turnId)).containsEntry("verdict", null);
    }

    @Test
    void requiresATokenAndAnAssistantRole() throws Exception {
        String turnId = askedTurn(employee());

        mockMvc.perform(put("/api/learning/assistant/turns/" + turnId + "/feedback").contentType(MediaType.APPLICATION_JSON)
                .content("{\"verdict\":\"up\"}")).andExpect(status().isUnauthorized());
        rate(asUser("employee@example.invalid", "ROLE_ADMIN"), turnId, "{\"verdict\":\"up\"}").andExpect(status().isForbidden());

        assertThat(usage(turnId)).containsEntry("verdict", null);
    }

    private String askedTurn(RequestPostProcessor user) throws Exception {
        STUBS.reply(INVESTIGATIONS, 200, ANSWER, Map.of());
        String response = mockMvc.perform(post("/api/learning/assistant/questions").with(user)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"question\":\"What is due soon?\"}"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return JsonPath.read(response, "$.turnId");
    }

    private ResultActions rate(RequestPostProcessor user, String turnId, String body) throws Exception {
        return mockMvc.perform(put("/api/learning/assistant/turns/" + turnId + "/feedback").with(user)
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private Map<String, Object> usage(String turnId) {
        return jdbc.queryForMap("SELECT verdict, verdict_reason, verdict_at FROM learning.assistant_usage WHERE turn_id = ?::uuid",
                turnId);
    }
}
