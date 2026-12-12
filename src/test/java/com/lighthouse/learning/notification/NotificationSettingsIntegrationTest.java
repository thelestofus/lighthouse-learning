package com.lighthouse.learning.notification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.lighthouse.learning.request.AbstractRequestIntegrationTest;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

class NotificationSettingsIntegrationTest extends AbstractRequestIntegrationTest {

    private static final String PATH = "/api/learning/notification-settings";

    @Test
    void returnsTheImmediateDefaultBeforeAnyChange() throws Exception {
        mockMvc.perform(get(PATH).with(training()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.transitionFrequency").value("IMMEDIATE"))
                .andExpect(jsonPath("$.defaultTransitionFrequency").value("IMMEDIATE"))
                .andExpect(jsonPath("$.changedBy").doesNotExist())
                .andExpect(jsonPath("$.changedAt").doesNotExist());
    }

    @Test
    void changesTheFrequencyRecordingTheAuthorAndAudit() throws Exception {
        update(training(), "DAILY")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.transitionFrequency").value("DAILY"))
                .andExpect(jsonPath("$.changedBy").value("training@example.invalid"));

        mockMvc.perform(get(PATH).with(training()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.transitionFrequency").value("DAILY"))
                .andExpect(jsonPath("$.changedBy").value("training@example.invalid"))
                .andExpect(jsonPath("$.changedAt").isNotEmpty());
        assertThat(auditRows("NOTIFICATION_SETTINGS_CHANGED")).containsExactly(
                "NOTIFICATION_SETTINGS|1|training@example.invalid|IMMEDIATE|DAILY");
    }

    @Test
    void resetsToImmediateAndAuditsEvenWhenAlreadyTheDefault() throws Exception {
        update(training(), "DAILY").andExpect(status().isOk());
        reset(training()).andExpect(status().isOk()).andExpect(jsonPath("$.transitionFrequency").value("IMMEDIATE"));
        reset(training()).andExpect(status().isOk()).andExpect(jsonPath("$.changedBy").value("training@example.invalid"));

        assertThat(auditRows("NOTIFICATION_SETTINGS_RESET")).containsExactly(
                "NOTIFICATION_SETTINGS|1|training@example.invalid|DAILY|IMMEDIATE",
                "NOTIFICATION_SETTINGS|1|training@example.invalid|IMMEDIATE|IMMEDIATE");
    }

    @Test
    void rejectsAnInvalidOrMissingFrequency() throws Exception {
        update(training(), "WEEKLY").andExpect(status().isBadRequest());
        mockMvc.perform(put(PATH).with(training()).contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest());

        assertThat(count("audit_event")).isZero();
    }

    @Test
    void deniesEveryRoleOtherThanTrainingAndAnonymousCallers() throws Exception {
        for (RequestPostProcessor user : List.of(employee(), manager(), finance())) {
            mockMvc.perform(get(PATH).with(user)).andExpect(status().isForbidden());
            update(user, "DAILY").andExpect(status().isForbidden());
            reset(user).andExpect(status().isForbidden());
        }
        mockMvc.perform(get(PATH)).andExpect(status().isUnauthorized());
        mockMvc.perform(put(PATH).contentType(MediaType.APPLICATION_JSON).content("{\"transitionFrequency\":\"DAILY\"}"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post(PATH + "/reset")).andExpect(status().isUnauthorized());

        assertThat(count("audit_event")).isZero();
    }

    private ResultActions update(RequestPostProcessor user, String frequency) throws Exception {
        return mockMvc.perform(put(PATH).with(user).contentType(MediaType.APPLICATION_JSON)
                .content("{\"transitionFrequency\":\"%s\"}".formatted(frequency)));
    }

    private ResultActions reset(RequestPostProcessor user) throws Exception {
        return mockMvc.perform(post(PATH + "/reset").with(user));
    }

    private List<String> auditRows(String action) {
        return jdbc.queryForList("""
                SELECT target_type || '|' || target_id || '|' || actor_username || '|' || (details::jsonb ->> 'old') || '|'
                    || (details::jsonb ->> 'new')
                FROM learning.audit_event WHERE action = ? ORDER BY occurred_at, id
                """, String.class, action);
    }
}
