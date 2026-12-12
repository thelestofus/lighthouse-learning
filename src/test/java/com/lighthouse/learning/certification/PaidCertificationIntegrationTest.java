package com.lighthouse.learning.certification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

class PaidCertificationIntegrationTest extends AbstractCertificationIntegrationTest {

    private static final String PENDING_APPROVAL = "APPROVAL_PENDING";

    @Test
    void opensAPaidRequestAtTheManagerStageLinkedBothWays() throws Exception {
        String response = registerPaid("250.00", "Needed for the next project").andExpect(status().isCreated())
                .andExpect(jsonPath("$.requestState").value("PENDING"))
                .andExpect(jsonPath("$.requestStage").value("MANAGER"))
                .andExpect(jsonPath("$.state").value("PENDING_VALIDATION"))
                .andExpect(jsonPath("$.validatedOn").doesNotExist())
                .andReturn().getResponse().getContentAsString();
        String certificationId = JsonPath.read(response, "$.id");
        String requestId = JsonPath.read(response, "$.requestId");

        assertThat(requestColumn(requestId, "certification_id")).isEqualTo(certificationId);
        assertThat(requestColumn(requestId, "course_id")).isNull();
        assertThat(requestColumn(requestId, "cost_eur")).isEqualTo("250.00");
        assertThat(requestColumn(requestId, "paid")).isEqualTo("true");
        assertThat(requestColumn(requestId, "justification")).isEqualTo("Needed for the next project");
        assertThat(requestColumn(requestId, "stage")).isEqualTo("MANAGER");
        assertThat(notifications(MANAGER, PENDING_APPROVAL)).isEqualTo(1);
        assertThat(inboxTypes(manager())).containsExactly(PENDING_APPROVAL);
        view(requestId, employee()).andExpect(status().isOk())
                .andExpect(jsonPath("$.certificationId").value(certificationId))
                .andExpect(jsonPath("$.certificationName").value("Paid Certificate"))
                .andExpect(jsonPath("$.courseId").doesNotExist())
                .andExpect(jsonPath("$.course").doesNotExist())
                .andExpect(jsonPath("$.paid").value(true));
        mockMvc.perform(get("/api/learning/certifications/" + certificationId).with(employee()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.requestId").value(requestId));
    }

    @Test
    void doesNotOpenARequestForAFreeCertification() throws Exception {
        registerPaid(null, null, false).andExpect(status().isCreated()).andExpect(jsonPath("$.requestId").doesNotExist())
                .andExpect(jsonPath("$.requestState").doesNotExist());

        assertThat(count("training_request")).isZero();
    }

    @Test
    void listsTheCertificationRequestInTheManagerTrainingAndFinanceQueues() throws Exception {
        String requestId = requestIdOf(registerPaid("250.00", "Needed"));

        mockMvc.perform(get("/api/learning/approvals").with(manager())).andExpect(jsonPath("$.items[0].id").value(requestId))
                .andExpect(jsonPath("$.items[0].certificationId").exists());
        approveThrough(requestId, "FINANCE");
        mockMvc.perform(get("/api/learning/approvals").with(finance())).andExpect(jsonPath("$.items[0].id").value(requestId));
        mockMvc.perform(get("/api/learning/approvals").param("state", "decided").with(training()))
                .andExpect(jsonPath("$.items[0].id").value(requestId));
    }

    @Test
    void advancesThroughManagerTrainingAndFinanceWithoutValidatingTheCertification() throws Exception {
        String response = registerPaid("250.00", "Needed").andReturn().getResponse().getContentAsString();
        String certificationId = JsonPath.read(response, "$.id");
        String requestId = JsonPath.read(response, "$.requestId");

        decide(requestId, manager(), "APPROVE", "MANAGER", 0, "key-manager").andExpect(status().isOk())
                .andExpect(jsonPath("$.stage").value("TRAINING"));
        decide(requestId, training(), "APPROVE", "TRAINING", 1, "key-training").andExpect(status().isOk())
                .andExpect(jsonPath("$.stage").value("FINANCE"));
        decide(requestId, finance(), "APPROVE", "FINANCE", 2, "key-finance").andExpect(status().isOk())
                .andExpect(jsonPath("$.state").value("APPROVED"));

        assertThat(requestColumn(requestId, "state")).isEqualTo("APPROVED");
        assertThat(column(certificationId, "state")).isEqualTo("PENDING_VALIDATION");
        assertThat(column(certificationId, "validated_on")).isNull();
        assertThat(notifications(TRAINING, PENDING_APPROVAL)).isEqualTo(1);
        assertThat(notifications(FINANCE, PENDING_APPROVAL)).isEqualTo(1);
        assertThat(notifications(EMPLOYEE, "REQUEST_APPROVED")).isEqualTo(1);
        mockMvc.perform(get("/api/learning/certifications/" + certificationId).with(employee()))
                .andExpect(jsonPath("$.requestState").value("APPROVED")).andExpect(jsonPath("$.requestStage").doesNotExist());
    }

    @Test
    void rejectingTheBudgetRejectsTheRequestAndLeavesTheCertificationPending() throws Exception {
        String response = registerPaid("250.00", "Needed").andReturn().getResponse().getContentAsString();
        String certificationId = JsonPath.read(response, "$.id");
        String requestId = JsonPath.read(response, "$.requestId");

        decide(requestId, manager(), "REJECT", "MANAGER", 0, "key-reject").andExpect(status().isOk())
                .andExpect(jsonPath("$.state").value("REJECTED"));

        assertThat(requestColumn(requestId, "state")).isEqualTo("REJECTED");
        assertThat(column(certificationId, "state")).isEqualTo("PENDING_VALIDATION");
        assertThat(notifications(EMPLOYEE, "REQUEST_REJECTED")).isEqualTo(1);
    }

    @Test
    void trainingValidationSetsTheValidationDateAndNeverChangesTheRequest() throws Exception {
        String response = registerPaid("250.00", "Needed").andReturn().getResponse().getContentAsString();
        String certificationId = JsonPath.read(response, "$.id");
        String requestId = JsonPath.read(response, "$.requestId");
        long requestVersion = Long.parseLong(requestColumn(requestId, "version"));

        decide(certificationId, "VALIDATE", 0, "validate-key").andExpect(status().isOk())
                .andExpect(jsonPath("$.state").value("VALIDATED"))
                .andExpect(jsonPath("$.validatedOn").value(column(certificationId, "validated_on")))
                .andExpect(jsonPath("$.requestState").value("PENDING"))
                .andExpect(jsonPath("$.requestStage").value("MANAGER"));

        assertThat(jdbc.queryForObject("""
                SELECT validated_on = (decided_at AT TIME ZONE 'UTC')::date FROM learning.certification WHERE certification_id = ?
                """, Boolean.class, certificationId)).isTrue();
        assertThat(requestColumn(requestId, "state")).isEqualTo("PENDING");
        assertThat(requestColumn(requestId, "stage")).isEqualTo("MANAGER");
        assertThat(Long.parseLong(requestColumn(requestId, "version"))).isEqualTo(requestVersion);
        assertThat(count("approval_decision")).isZero();
        assertThat(eventValidatedOn("learning.certification.validated")).isEqualTo(column(certificationId, "validated_on"));
    }

    @Test
    void importedValidatedCertificationsKeepNoValidationDateAndNoDecisionDate() {
        importDataset("CERTIFICATIONS", true, List.of(importedRow("CERT-IMP-V", "Validated"),
                importedRow("CERT-IMP-R", "Rejected"), importedRow("CERT-IMP-P", "Pending")));
        awaitEvents(1);

        assertThat(column("CERT-IMP-V", "state")).isEqualTo("VALIDATED");
        assertThat(column("CERT-IMP-V", "validated_on")).isNull();
        assertThat(column("CERT-IMP-V", "decided_at")).isNull();
        assertThat(column("CERT-IMP-V", "decided_by_person_id")).isNull();
        assertThat(column("CERT-IMP-R", "state")).isEqualTo("REJECTED");
        assertThat(column("CERT-IMP-R", "decided_at")).isNull();
        assertThat(column("CERT-IMP-P", "validated_on")).isNull();
        assertThat(eventValidatedOn("learning.certification.validated")).isNull();
        assertThat(count("training_request")).isZero();
    }

    @Test
    void rejectsRenewingAnotherPersonsCertification() throws Exception {
        insertCertificationOf("CERT-OTHER", OTHER_EMPLOYEE);

        registerPaid(null, null, false, "CERT-OTHER").andExpect(status().isBadRequest());
        registerPaid(null, null, false, "CERT-MISSING").andExpect(status().isBadRequest());

        assertThat(count("certification")).isEqualTo(1);
    }

    @Test
    void requiresAPositiveCostForAPaidCertification() throws Exception {
        registerPaid(null, "Needed").andExpect(status().isBadRequest());
        registerPaid("0", "Needed").andExpect(status().isBadRequest());

        assertThat(count("certification")).isZero();
        assertThat(count("training_request")).isZero();
    }

    @Test
    void keepsBothCertificationsAndExposesTheRenewerOnTheOldOne() throws Exception {
        String oldId = registerWithReference();
        String renewalResponse = registerPaid("90.00", "Renewal", true, oldId).andExpect(status().isCreated())
                .andExpect(jsonPath("$.renewsCertificationId").value(oldId)).andReturn().getResponse().getContentAsString();
        String newId = JsonPath.read(renewalResponse, "$.id");

        mockMvc.perform(get("/api/learning/certifications/" + oldId).with(employee()))
                .andExpect(jsonPath("$.renewedBy").doesNotExist());
        jdbc.update("UPDATE learning.certification SET state = 'VALIDATED' WHERE certification_id = ?", newId);
        mockMvc.perform(get("/api/learning/certifications/" + oldId).with(employee()))
                .andExpect(jsonPath("$.renewedBy").value(newId));
        mockMvc.perform(get("/api/learning/certifications/" + newId).with(employee()))
                .andExpect(jsonPath("$.renewedBy").doesNotExist());
        assertThat(count("certification")).isEqualTo(2);
        assertThat(column(oldId, "state")).isEqualTo("PENDING_VALIDATION");
    }

    @Test
    void pointsOnlyToTheValidatedRenewalInForceEvenWhenANewerOneIsPendingOrRejected() throws Exception {
        String oldId = registerWithReference();
        String validatedId = JsonPath.read(registerPaid(null, null, false, oldId).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString(), "$.id");
        String rejectedId = JsonPath.read(registerPaid(null, null, false, oldId).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString(), "$.id");
        registerPaid(null, null, false, oldId).andExpect(status().isCreated());
        jdbc.update("UPDATE learning.certification SET state = 'VALIDATED', created_at = created_at - interval '2 minutes' WHERE certification_id = ?", validatedId);
        jdbc.update("UPDATE learning.certification SET state = 'REJECTED', created_at = created_at - interval '1 minute' WHERE certification_id = ?", rejectedId);

        mockMvc.perform(get("/api/learning/certifications/" + oldId).with(employee()))
                .andExpect(jsonPath("$.renewedBy").value(validatedId));
        jdbc.update("UPDATE learning.certification SET state = 'REJECTED' WHERE certification_id = ?", validatedId);
        mockMvc.perform(get("/api/learning/certifications/" + oldId).with(employee()))
                .andExpect(jsonPath("$.renewedBy").doesNotExist());
    }

    private ResultActions registerPaid(String cost, String justification) throws Exception {
        return registerPaid(cost, justification, true);
    }

    private ResultActions registerPaid(String cost, String justification, boolean paid)
            throws Exception {
        return registerPaid(cost, justification, paid, null);
    }

    private ResultActions registerPaid(String cost, String justification, boolean paid,
            String renews) throws Exception {
        String body = "{\"name\":\"Paid Certificate\",\"issuer\":\"Example Institute\",\"obtainedDate\":\"2026-01-10\","
                + "\"expirationDate\":\"2027-12-31\",\"roleRelevant\":true,\"evidenceReference\":\"evidence://synthetic/p\","
                + "\"paid\":" + paid + (cost == null ? "" : ",\"costEur\":" + cost)
                + (justification == null ? "" : ",\"justification\":\"" + justification + "\"")
                + (renews == null ? "" : ",\"renewsCertificationId\":\"" + renews + "\"") + "}";
        return mockMvc.perform(post("/api/learning/certifications").with(employee()).contentType(MediaType.APPLICATION_JSON)
                .content(body));
    }

    private String requestIdOf(ResultActions registration) throws Exception {
        return JsonPath.read(registration.andReturn().getResponse().getContentAsString(), "$.requestId");
    }

    private String requestColumn(String requestId, String column) {
        return jdbc.queryForObject("SELECT " + column + "::text FROM learning.training_request WHERE request_id = ?",
                String.class, requestId);
    }

    private String eventValidatedOn(String eventType) {
        return jdbc.queryForObject("SELECT payload::jsonb ->> 'validatedOn' FROM learning.outbox_event WHERE event_type = ?",
                String.class, eventType);
    }

    private void insertCertificationOf(String id, UUID personId) {
        jdbc.update("""
                INSERT INTO learning.certification (certification_id, person_id, name, issuer, obtained_date, expiration_date,
                    role_relevant, paid, cost_eur, state, evidence_reference, created_at, updated_at, version)
                VALUES (?, ?, 'Synthetic', 'Example', '2019-01-01', '2099-01-01', true, false, 0, 'VALIDATED',
                    'evidence://synthetic', now(), now(), 0)
                """, id, personId);
    }

    private static Map<String, String> importedRow(String id, String validationState) {
        return Map.of("CertificationID", id, "EmployeeEmail", "employee@example.invalid", "Name", "Synthetic Certificate",
                "Issuer", "Example Institute", "ObtainedDate", "2026-01-10", "ExpirationDate", "2099-12-31",
                "RoleRelevant", "True", "ValidationState", validationState, "EvidenceReference", "evidence://synthetic/" + id,
                "CostEUR", "0");
    }
}
