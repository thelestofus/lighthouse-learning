package com.lighthouse.learning.request;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

@ExtendWith(OutputCaptureExtension.class)
class RequestScopeIntegrationTest extends AbstractRequestIntegrationTest {

    @Test
    void refusesTrainingBeforeItsStageAndChangesNothing() throws Exception {
        String requestId = createRequest(PAID_COURSE);

        decide(requestId, training(), "APPROVE", "TRAINING", 0, "key-training-early").andExpect(status().isConflict())
                .andExpect(jsonPath("$.type").value("https://lighthouse.local/problems/stage-not-reached"));

        assertThat(column(requestId, "stage")).isEqualTo("MANAGER");
        assertThat(column(requestId, "version")).isEqualTo("0");
        assertThat(count("approval_decision")).isZero();
        assertThat(count("idempotency_key")).isZero();
    }

    @Test
    void scopesTheTrainingApprovalsToConfiguredApprovers() throws Exception {
        String requestId = createRequest(PAID_COURSE);
        approveThrough(requestId, "TRAINING");

        approvals(training(), "pending").andExpect(jsonPath("$.totalItems").value(1))
                .andExpect(jsonPath("$.items[0].id").value(requestId));
        approvals(training(), "decided").andExpect(jsonPath("$.totalItems").value(0));
        jdbc.update("DELETE FROM learning.approver");
        approvals(training(), "pending").andExpect(jsonPath("$.totalItems").value(0));
        view(requestId, training()).andExpect(status().isNotFound());
        jdbc.update("INSERT INTO learning.approver (stage, person_id) VALUES ('TRAINING', ?)", TRAINING);

        decide(requestId, training(), "APPROVE", "TRAINING", 1, "key-training-scope").andExpect(status().isOk());
        approvals(training(), "decided").andExpect(jsonPath("$.totalItems").value(1))
                .andExpect(jsonPath("$.items[0].id").value(requestId));
        approvals(training(), "pending").andExpect(jsonPath("$.totalItems").value(0));
        jdbc.update("DELETE FROM learning.approver");
        approvals(training(), "decided").andExpect(jsonPath("$.totalItems").value(0));
    }

    @Test
    void scopesTheFinanceApprovalsToConfiguredApprovers() throws Exception {
        String requestId = createRequest(PAID_COURSE);
        String freeRequestId = createRequest(FREE_COURSE);
        approveThrough(requestId, "FINANCE");
        approveThrough(freeRequestId, "TRAINING");

        approvals(finance(), "pending").andExpect(jsonPath("$.totalItems").value(1))
                .andExpect(jsonPath("$.items[0].id").value(requestId));
        jdbc.update("DELETE FROM learning.approver");
        approvals(finance(), "pending").andExpect(jsonPath("$.totalItems").value(0));
        view(requestId, finance()).andExpect(status().isNotFound());
        decide(requestId, finance(), "APPROVE", "FINANCE", 2, "key-finance-scope").andExpect(status().isNotFound());
        jdbc.update("INSERT INTO learning.approver (stage, person_id) VALUES ('FINANCE', ?)", FINANCE);

        view(requestId, finance()).andExpect(status().isOk());
        decide(requestId, finance(), "APPROVE", "FINANCE", 2, "key-finance-scope").andExpect(status().isOk());
        approvals(finance(), "decided").andExpect(jsonPath("$.totalItems").value(1))
                .andExpect(jsonPath("$.items[0].id").value(requestId));
        jdbc.update("DELETE FROM learning.approver");
        approvals(finance(), "decided").andExpect(jsonPath("$.totalItems").value(0));
    }

    @Test
    void hidesARequestFromItsOwnRequesterWhenDecidingAndLogsTheDenial(CapturedOutput output) throws Exception {
        jdbc.update("UPDATE learning.person_directory SET manager_person_id = ? WHERE person_id = ?", MANAGER, TRAINING);
        String requestId = createTrainingRequest();
        decide(requestId, manager(), "APPROVE", "MANAGER", 0, "key-own-manager").andExpect(status().isOk());

        decide(requestId, training(), "APPROVE", "TRAINING", 1, "key-own-training").andExpect(status().isNotFound());

        assertThat(column(requestId, "stage")).isEqualTo("TRAINING");
        assertThat(count("approval_decision")).isEqualTo(1);
        assertThat(output.getOut()).contains("\"reason\":\"own_request\"").contains("\"outcome\":\"denied\"");
    }

    @Test
    void letsAManagerWhoIsAlsoATrainingApproverDecideTheManagerStageWithAManagerSession() throws Exception {
        jdbc.update("INSERT INTO learning.approver (stage, person_id) VALUES ('TRAINING', ?)", MANAGER);
        String requestId = createRequest(PAID_COURSE);

        decide(requestId, manager(), "APPROVE", "MANAGER", 0, "key-dual-manager").andExpect(status().isOk())
                .andExpect(jsonPath("$.stage").value("TRAINING"));
        decide(requestId, asUser("manager@example.invalid", "ROLE_TRAINING"), "APPROVE", "TRAINING", 1, "key-dual-training")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.stage").value("FINANCE"));
    }

    @Test
    void refusesARequestWhenTheManagerIsInactiveOrMissingFromTheDirectory() throws Exception {
        jdbc.update("UPDATE learning.person_directory SET active = false WHERE person_id = ?", MANAGER);
        postRequest(employee()).andExpect(status().isConflict())
                .andExpect(jsonPath("$.type").value("https://lighthouse.local/problems/no-manager"));

        jdbc.update("UPDATE learning.person_directory SET active = true, manager_person_id = ? WHERE person_id = ?",
                UUID.randomUUID(), EMPLOYEE);
        postRequest(employee()).andExpect(status().isConflict())
                .andExpect(jsonPath("$.type").value("https://lighthouse.local/problems/no-manager"));

        assertThat(count("training_request")).isZero();
        assertThat(count("outbox_event")).isZero();
    }

    @Test
    void treatsTheSameIdempotencyKeyFromAnotherUserAsADifferentKey() throws Exception {
        String requestId = createRequest(PAID_COURSE);

        decide(requestId, manager(), "APPROVE", "MANAGER", 0, "key-shared-1").andExpect(status().isOk())
                .andExpect(jsonPath("$.stage").value("TRAINING"));
        decide(requestId, training(), "APPROVE", "TRAINING", 1, "key-shared-1").andExpect(status().isOk())
                .andExpect(jsonPath("$.stage").value("FINANCE"))
                .andExpect(jsonPath("$.version").value(2));

        assertThat(count("approval_decision")).isEqualTo(2);
        assertThat(count("idempotency_key")).isEqualTo(2);
    }

    private ResultActions approvals(RequestPostProcessor user, String state) throws Exception {
        return mockMvc.perform(get("/api/learning/approvals").param("state", state).with(user));
    }

    private ResultActions postRequest(RequestPostProcessor user) throws Exception {
        return mockMvc.perform(post("/api/learning/requests").with(user).contentType(MediaType.APPLICATION_JSON)
                .content("{\"courseId\":\"%s\",\"justification\":\"Needed\"}".formatted(PAID_COURSE)));
    }

    private String createTrainingRequest() throws Exception {
        String body = postRequest(training()).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.id");
    }
}
