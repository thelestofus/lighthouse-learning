package com.lighthouse.learning.request;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

class ApproverApiIntegrationTest extends AbstractRequestIntegrationTest {

    private static final String BASE = "/api/learning/approvers";

    @Test
    void replacesTheConfiguredApproversAndAuditsIt() throws Exception {
        mockMvc.perform(get(BASE).with(training()))
                .andExpect(jsonPath("$.training[0]").value(TRAINING.toString()))
                .andExpect(jsonPath("$.finance[0]").value(FINANCE.toString()));

        mockMvc.perform(put(BASE).with(training()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"training\":[],\"finance\":[\"%s\",\"%s\"]}".formatted(FINANCE, TRAINING)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.training.length()").value(0))
                .andExpect(jsonPath("$.finance.length()").value(2));

        assertThat(count("approver")).isEqualTo(2);
        assertThat(count("audit_event")).isEqualTo(1);
    }

    @Test
    void protectsTheConfiguration() throws Exception {
        String unknown = "{\"training\":[\"00000000-0000-0000-0000-00000000dead\"],\"finance\":[]}";

        mockMvc.perform(get(BASE).with(finance())).andExpect(status().isForbidden());
        mockMvc.perform(put(BASE).with(manager()).contentType(MediaType.APPLICATION_JSON).content(unknown))
                .andExpect(status().isForbidden());
        mockMvc.perform(put(BASE).with(training()).contentType(MediaType.APPLICATION_JSON).content(unknown))
                .andExpect(status().isBadRequest());
        mockMvc.perform(put(BASE).with(training()).contentType(MediaType.APPLICATION_JSON).content("{\"training\":[]}"))
                .andExpect(status().isBadRequest());

        assertThat(count("approver")).isEqualTo(2);
    }
}
