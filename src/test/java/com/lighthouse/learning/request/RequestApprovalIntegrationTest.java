package com.lighthouse.learning.request;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

class RequestApprovalIntegrationTest extends AbstractRequestIntegrationTest {

    @Test
    void walksAPaidRequestThroughManagerTrainingAndFinance() throws Exception {
        String requestId = createRequest(PAID_COURSE);

        view(requestId, employee()).andExpect(status().isOk())
                .andExpect(jsonPath("$.state").value("PENDING"))
                .andExpect(jsonPath("$.stage").value("MANAGER"))
                .andExpect(jsonPath("$.paid").value(true))
                .andExpect(jsonPath("$.costEur").value(100.0))
                .andExpect(jsonPath("$.version").value(0))
                .andExpect(jsonPath("$.manager").value("Person manager"));
        assertThat(requestId).matches("REQ-[A-Z2-7]{8}");
        mockMvc.perform(get("/api/learning/approvals").with(manager()))
                .andExpect(jsonPath("$.totalItems").value(1))
                .andExpect(jsonPath("$.items[0].id").value(requestId));

        decide(requestId, manager(), "APPROVE", "MANAGER", 0, "key-manager-1").andExpect(status().isOk())
                .andExpect(jsonPath("$.stage").value("TRAINING"))
                .andExpect(jsonPath("$.version").value(1));
        decide(requestId, training(), "APPROVE", "TRAINING", 1, "key-training-1").andExpect(status().isOk())
                .andExpect(jsonPath("$.stage").value("FINANCE"));
        mockMvc.perform(get("/api/learning/approvals").with(finance()))
                .andExpect(jsonPath("$.items[0].id").value(requestId));
        decide(requestId, finance(), "APPROVE", "FINANCE", 2, "key-finance-1").andExpect(status().isOk())
                .andExpect(jsonPath("$.state").value("APPROVED"))
                .andExpect(jsonPath("$.stage").doesNotExist())
                .andExpect(jsonPath("$.version").value(3));

        view(requestId, employee())
                .andExpect(jsonPath("$.steps[0].status").value("done"))
                .andExpect(jsonPath("$.steps[1].status").value("done"))
                .andExpect(jsonPath("$.steps[2].status").value("done"))
                .andExpect(jsonPath("$.decisions.length()").value(3));
        assertThat(count("approval_decision")).isEqualTo(3);
        assertThat(count("outbox_event")).isEqualTo(4);
        assertThat(notifications(MANAGER, "APPROVAL_PENDING")).isEqualTo(1);
        assertThat(notifications(TRAINING, "APPROVAL_PENDING")).isEqualTo(1);
        assertThat(notifications(FINANCE, "APPROVAL_PENDING")).isEqualTo(1);
        assertThat(notifications(EMPLOYEE, "REQUEST_APPROVED")).isEqualTo(1);
        mockMvc.perform(get("/api/learning/approvals").param("state", "decided").with(manager()))
                .andExpect(jsonPath("$.items[0].id").value(requestId));
        mockMvc.perform(get("/api/learning/requests/mine").with(employee()))
                .andExpect(jsonPath("$.totalItems").value(1));
    }

    @ParameterizedTest
    @EnumSource(RequestStage.class)
    void endsTheRequestWhenAnyStageRejects(RequestStage stage) throws Exception {
        String requestId = createRequest(PAID_COURSE);
        approveThrough(requestId, stage.name());
        var user = switch (stage) {
            case MANAGER -> manager();
            case TRAINING -> training();
            case FINANCE -> finance();
        };

        decide(requestId, user, "REJECT", stage.name(), stage.ordinal(), "key-reject-" + stage).andExpect(status().isOk())
                .andExpect(jsonPath("$.state").value("REJECTED"))
                .andExpect(jsonPath("$.stage").doesNotExist());

        assertThat(notifications(EMPLOYEE, "REQUEST_REJECTED")).isEqualTo(1);
        decide(requestId, user, "APPROVE", stage.name(), stage.ordinal() + 1, "key-after-" + stage)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.type").value("https://lighthouse.local/problems/state-changed"));
        assertThat(column(requestId, "state")).isEqualTo("REJECTED");
    }

    @Test
    void refusesFinanceBeforeItsStageAndChangesNothing() throws Exception {
        String requestId = createRequest(PAID_COURSE);

        decide(requestId, finance(), "APPROVE", "FINANCE", 0, "key-finance-early").andExpect(status().isConflict())
                .andExpect(jsonPath("$.type").value("https://lighthouse.local/problems/stage-not-reached"));

        assertThat(column(requestId, "state")).isEqualTo("PENDING");
        assertThat(column(requestId, "stage")).isEqualTo("MANAGER");
        assertThat(column(requestId, "version")).isEqualTo("0");
        assertThat(count("approval_decision")).isZero();
        assertThat(count("outbox_event")).isEqualTo(1);
        assertThat(count("idempotency_key")).isZero();
    }

    @Test
    void hidesTheRequestFromTheManagerOfAnotherTeam() throws Exception {
        String requestId = createRequest(PAID_COURSE);

        view(requestId, otherManager()).andExpect(status().isNotFound());
        decide(requestId, otherManager(), "APPROVE", "MANAGER", 0, "key-other-manager").andExpect(status().isNotFound());
        mockMvc.perform(get("/api/learning/approvals").with(otherManager())).andExpect(jsonPath("$.totalItems").value(0));

        assertThat(count("approval_decision")).isZero();
        assertThat(column(requestId, "version")).isEqualTo("0");
    }

    @Test
    void skipsFinanceForAFreeRequest() throws Exception {
        String requestId = createRequest(FREE_COURSE);
        approveThrough(requestId, "TRAINING");

        decide(requestId, training(), "APPROVE", "TRAINING", 1, "key-training-free").andExpect(status().isOk())
                .andExpect(jsonPath("$.state").value("APPROVED"))
                .andExpect(jsonPath("$.paid").value(false))
                .andExpect(jsonPath("$.steps[2].status").value("skip"));
        decide(requestId, finance(), "APPROVE", "FINANCE", 2, "key-finance-free").andExpect(status().isNotFound());
        view(requestId, finance()).andExpect(status().isNotFound());
    }

    @Test
    void replaysTheFirstResponseForTheSameIdempotencyKey() throws Exception {
        String requestId = createRequest(PAID_COURSE);

        decide(requestId, manager(), "APPROVE", "MANAGER", 0, "key-duplicate-1").andExpect(status().isOk())
                .andExpect(jsonPath("$.version").value(1));
        decide(requestId, manager(), "APPROVE", "MANAGER", 0, "key-duplicate-1").andExpect(status().isOk())
                .andExpect(jsonPath("$.version").value(1))
                .andExpect(jsonPath("$.stage").value("TRAINING"));

        assertThat(count("approval_decision")).isEqualTo(1);
        assertThat(count("outbox_event")).isEqualTo(2);
        assertThat(notifications(TRAINING, "APPROVAL_PENDING")).isEqualTo(1);
        assertThat(count("audit_event")).isEqualTo(2);
    }

    @Test
    void answersWithTheCurrentRequestWhenTheVersionIsStale() throws Exception {
        String requestId = createRequest(PAID_COURSE);

        decide(requestId, manager(), "APPROVE", "MANAGER", 7, "key-stale-1").andExpect(status().isConflict())
                .andExpect(jsonPath("$.type").value("https://lighthouse.local/problems/state-changed"))
                .andExpect(jsonPath("$.request.id").value(requestId))
                .andExpect(jsonPath("$.request.version").value(0))
                .andExpect(jsonPath("$.request.stage").value("MANAGER"));
        decide(requestId, manager(), "APPROVE", "TRAINING", 0, "key-stale-2").andExpect(status().isConflict())
                .andExpect(jsonPath("$.request.stage").value("MANAGER"));

        assertThat(count("approval_decision")).isZero();
    }

    @Test
    void validatesTheCallerAndTheDecisionBody() throws Exception {
        String requestId = createRequest(PAID_COURSE);
        String url = "/api/learning/requests/" + requestId + "/decisions";
        String body = "{\"decision\":\"APPROVE\",\"expectedStage\":\"MANAGER\",\"expectedVersion\":0}";

        decide(requestId, employee(), "APPROVE", "MANAGER", 0, "key-employee-1").andExpect(status().isForbidden());
        decide(requestId, manager(), "APPROVE", "MANAGER", 0, "short").andExpect(status().isBadRequest());
        mockMvc.perform(post(url).with(manager()).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post(url).with(manager()).header("Idempotency-Key", "key-body-1")
                .contentType(MediaType.APPLICATION_JSON).content("{\"decision\":\"MAYBE\"}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post(url).contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/learning/approvals").with(employee())).andExpect(status().isForbidden());
        decide(requestId, manager(), "APPROVE", "MANAGER", 0, "key-ok-12345").andExpect(status().isOk());
    }

    @Test
    void refusesATrainingPersonThatIsNotAConfiguredApprover() throws Exception {
        String requestId = createRequest(PAID_COURSE);
        approveThrough(requestId, "TRAINING");
        jdbc.update("DELETE FROM learning.approver");

        decide(requestId, training(), "APPROVE", "TRAINING", 1, "key-unconfigured").andExpect(status().isNotFound());

        assertThat(column(requestId, "stage")).isEqualTo("TRAINING");
    }

    @Test
    void showsAPaidRequestToFinanceOnlyFromItsStage() throws Exception {
        String requestId = createRequest(PAID_COURSE);

        view(requestId, finance()).andExpect(status().isNotFound());
        approveThrough(requestId, "FINANCE");
        view(requestId, finance()).andExpect(status().isOk());
        view(requestId, training()).andExpect(status().isOk());
        view(requestId, manager()).andExpect(status().isOk());
        view(requestId, asUser("other.employee@example.invalid", "ROLE_EMPLOYEE")).andExpect(status().isNotFound());
    }

    @Test
    void refusesRequestsForUnavailableCoursesAndRequestersWithoutManager() throws Exception {
        insertCourse("C-OLD", "10.00", false);
        List<String> unavailable = List.of("C-OLD", "C-MISSING");

        for (String courseId : unavailable) {
            postRequest(courseId, employee()).andExpect(status().isConflict())
                    .andExpect(jsonPath("$.type").value("https://lighthouse.local/problems/course-not-available"));
        }
        postRequest(PAID_COURSE, asUser("orphan@example.invalid", "ROLE_EMPLOYEE")).andExpect(status().isConflict())
                .andExpect(jsonPath("$.type").value("https://lighthouse.local/problems/no-manager"));
        postRequest(PAID_COURSE, training()).andExpect(status().isConflict());
        postRequest(PAID_COURSE, finance()).andExpect(status().isForbidden());

        assertThat(count("training_request")).isZero();
    }

    @Test
    void blocksNewRequestsForADeactivatedCourseButKeepsTheExistingOnes() throws Exception {
        String requestId = createRequest(PAID_COURSE);

        mockMvc.perform(post("/api/learning/catalog/" + PAID_COURSE + "/deactivate").with(training()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.active").value(false));

        postRequest(PAID_COURSE, employee()).andExpect(status().isConflict());
        view(requestId, employee()).andExpect(status().isOk()).andExpect(jsonPath("$.courseId").value(PAID_COURSE));
        decide(requestId, manager(), "APPROVE", "MANAGER", 0, "key-deactivated").andExpect(status().isOk());
    }

    private ResultActions postRequest(String courseId, RequestPostProcessor user) throws Exception {
        return mockMvc.perform(post("/api/learning/requests").with(user).contentType(MediaType.APPLICATION_JSON)
                .content("{\"courseId\":\"%s\",\"justification\":\"Needed\"}".formatted(courseId)));
    }
}
