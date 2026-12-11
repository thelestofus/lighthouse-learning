package com.lighthouse.learning.certification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MvcResult;

class CertificationDecisionIntegrationTest extends AbstractCertificationIntegrationTest {

    @Test
    void validatesWithTheDecisionAuditAndEventInOneCommit() throws Exception {
        String id = registerWithReference();

        decide(id, "VALIDATE", 0, "key-validate-1").andExpect(status().isOk()).andExpect(jsonPath("$.state").value("VALIDATED"));

        assertThat(column(id, "state")).isEqualTo("VALIDATED");
        assertThat(outboxEvents("learning.certification.validated")).isEqualTo(1);
        String payload = jdbc.queryForObject("SELECT payload FROM learning.outbox_event WHERE event_type = ?", String.class,
                "learning.certification.validated");
        assertThat((String) JsonPath.read(payload, "$.certificationId")).isEqualTo(id);
        assertThat((String) JsonPath.read(payload, "$.emailKey")).isEqualTo("employee@example.invalid");
        assertThat((String) JsonPath.read(payload, "$.validationState")).isEqualTo("VALIDATED");
        assertThat(count("audit_event")).isPositive();
        assertThat(notifications(EMPLOYEE, "CERTIFICATION_VALIDATED")).isEqualTo(1);
    }

    @Test
    void rejectsAndPublishesTheRejectionEvent() throws Exception {
        String id = registerWithReference();

        decide(id, "REJECT", 0, "key-reject-001").andExpect(status().isOk()).andExpect(jsonPath("$.state").value("REJECTED"));

        assertThat(outboxEvents("learning.certification.rejected")).isEqualTo(1);
    }

    @Test
    void replaysTheSameResponseForTheSameKeyWithoutAnotherDecision() throws Exception {
        String id = registerWithReference();
        String first = decide(id, "VALIDATE", 0, "key-replay-001").andExpect(status().isOk()).andReturn().getResponse()
                .getContentAsString();

        String second = decide(id, "VALIDATE", 0, "key-replay-001").andExpect(status().isOk()).andReturn().getResponse()
                .getContentAsString();

        assertThat(second).isEqualTo(first);
        assertThat(outboxEvents("learning.certification.validated")).isEqualTo(1);
        assertThat(column(id, "version")).isEqualTo("1");
    }

    @Test
    void answersConflictForAStaleVersion() throws Exception {
        String id = registerWithReference();
        decide(id, "VALIDATE", 0, "key-first-001").andExpect(status().isOk());

        decide(id, "REJECT", 0, "key-stale-001").andExpect(status().isConflict())
                .andExpect(jsonPath("$.type").value("https://lighthouse.local/problems/state-changed"));

        assertThat(column(id, "state")).isEqualTo("VALIDATED");
        assertThat(outboxEvents("learning.certification.rejected")).isZero();
    }

    @Test
    void refusesDecisionsFromNonTrainingRoles() throws Exception {
        String id = registerWithReference();

        mockMvc.perform(post("/api/learning/certifications/" + id + "/decisions").with(manager())
                .header("Idempotency-Key", "key-manager-1").contentType("application/json")
                .content("{\"decision\":\"VALIDATE\",\"expectedVersion\":0}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/learning/certifications/" + id + "/decisions").header("Idempotency-Key", "key-anon-0001")
                .contentType("application/json").content("{\"decision\":\"VALIDATE\",\"expectedVersion\":0}"))
                .andExpect(status().isUnauthorized());
    }

    @RepeatedTest(10)
    void givesOneDecisionForSimultaneousConfirmations() throws Exception {
        String id = registerWithReference();
        CyclicBarrier start = new CyclicBarrier(2);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            List<Future<MvcResult>> attempts = new ArrayList<>();
            for (String key : List.of("key-race-first", "key-race-second")) {
                attempts.add(pool.submit(decisionAfter(start, id, key)));
            }
            List<Integer> statuses = new ArrayList<>();
            for (Future<MvcResult> attempt : attempts) {
                statuses.add(attempt.get().getResponse().getStatus());
            }
            assertThat(statuses).containsExactlyInAnyOrder(200, 409);
        } finally {
            pool.shutdownNow();
        }
        assertThat(outboxEvents("learning.certification.validated")).isEqualTo(1);
        assertThat(column(id, "version")).isEqualTo("1");
    }

    private Callable<MvcResult> decisionAfter(CyclicBarrier start, String certificationId, String key) {
        return () -> {
            start.await();
            return decide(certificationId, "VALIDATE", 0, key).andReturn();
        };
    }
}
