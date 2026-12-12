package com.lighthouse.learning.request;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.lighthouse.learning.notification.NotificationService;
import com.lighthouse.learning.platform.security.LighthouseRole;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

class RequestNotificationRolesIntegrationTest extends AbstractRequestIntegrationTest {

    private static final String PENDING = "APPROVAL_PENDING";

    @Autowired
    private NotificationService notificationService;

    @BeforeEach
    void makeTrainingAndFinanceTheSamePerson() {
        jdbc.update("DELETE FROM learning.approver");
        jdbc.update("INSERT INTO learning.approver (stage, person_id) VALUES ('TRAINING', ?), ('FINANCE', ?)", TRAINING, TRAINING);
    }

    @Test
    void deliversTheTrainingNoticeOnlyToTheTrainingLogin() throws Exception {
        String requestId = createRequest(PAID_COURSE);
        approveThrough(requestId, "TRAINING");

        assertThat(inboxTypes(trainingLogin())).containsExactly(PENDING);
        assertThat(inboxTypes(financeLogin())).isEmpty();
        mockMvc.perform(get("/api/learning/notifications").param("unreadOnly", "true").with(financeLogin()))
                .andExpect(jsonPath("$.totalItems").value(0));
        mockMvc.perform(post("/api/learning/notifications/" + pendingId("TRAINING") + "/read").with(financeLogin()))
                .andExpect(status().isNotFound());
        assertThat(jdbc.queryForObject("SELECT read_at IS NULL FROM learning.notification WHERE id = ?::uuid", Boolean.class,
                pendingId("TRAINING"))).isTrue();
        mockMvc.perform(post("/api/learning/notifications/" + pendingId("TRAINING") + "/read").with(trainingLogin()))
                .andExpect(status().isOk());
    }

    @Test
    void deliversTheFinanceNoticeWhenTheRequestAdvancesAndKeepsItAwayFromTraining() throws Exception {
        String requestId = createRequest(PAID_COURSE);
        approveThrough(requestId, "FINANCE");

        assertThat(inboxTypes(financeLogin())).containsExactly(PENDING);
        assertThat(inboxTypes(trainingLogin())).containsExactly(PENDING);
        assertThat(roles()).containsExactlyInAnyOrder("MANAGER", "TRAINING", "FINANCE");
        mockMvc.perform(post("/api/learning/notifications/" + pendingId("FINANCE") + "/read").with(trainingLogin()))
                .andExpect(status().isNotFound());
        mockMvc.perform(post("/api/learning/notifications/" + pendingId("FINANCE") + "/read").with(financeLogin()))
                .andExpect(status().isOk());
    }

    @Test
    void sendsTheManagerStageNoticeToTheManagerWithTheManagerRole() throws Exception {
        createRequest(PAID_COURSE);

        assertThat(notifications(MANAGER, PENDING)).isEqualTo(1);
        assertThat(roles()).containsExactly("MANAGER");
        assertThat(inboxTypes(manager())).containsExactly(PENDING);
        assertThat(inboxTypes(employee())).isEmpty();
    }

    @Test
    void sendsTheFinalDecisionToTheRequesterAsAPersonalNotice() throws Exception {
        String approved = createRequest(PAID_COURSE);
        approveThrough(approved, "FINANCE");
        decide(approved, financeLogin(), "APPROVE", "FINANCE", 2, "key-finance-final").andExpect(status().isOk());
        String rejected = createRequest(FREE_COURSE);
        decide(rejected, manager(), "REJECT", "MANAGER", 0, "key-reject-manager").andExpect(status().isOk());

        assertPersonalNotice(EMPLOYEE, "REQUEST_APPROVED", employee());
        assertPersonalNotice(EMPLOYEE, "REQUEST_REJECTED", employee());
    }

    @Test
    void keepsASingleNoticePerAuthorizedRecipientWhenTheSameEventIsRedelivered() throws Exception {
        UUID eventId = UUID.randomUUID();

        for (int delivery = 0; delivery < 2; delivery++) {
            notificationService.notify(TRAINING, LighthouseRole.TRAINING, PENDING, Map.of(), eventId);
            notificationService.notify(TRAINING, LighthouseRole.FINANCE, PENDING, Map.of(), eventId);
            notificationService.notify(TRAINING, "REQUEST_APPROVED", Map.of(), eventId);
        }

        assertThat(count("notification")).isEqualTo(3);
        assertThat(inboxTypes(trainingLogin())).containsExactlyInAnyOrder(PENDING, "REQUEST_APPROVED");
        assertThat(inboxTypes(financeLogin())).containsExactlyInAnyOrder(PENDING, "REQUEST_APPROVED");
    }

    private List<String> roles() {
        return jdbc.queryForList("SELECT recipient_role FROM learning.notification WHERE type = ? AND recipient_role IS NOT NULL",
                String.class, PENDING);
    }

    private String pendingId(String role) {
        return jdbc.queryForObject("SELECT id::text FROM learning.notification WHERE type = ? AND recipient_role = ?",
                String.class, PENDING, role);
    }

    private static RequestPostProcessor trainingLogin() {
        return asUser("training@example.invalid", "ROLE_TRAINING");
    }

    private static RequestPostProcessor financeLogin() {
        return asUser("training@example.invalid", "ROLE_FINANCE");
    }
}
