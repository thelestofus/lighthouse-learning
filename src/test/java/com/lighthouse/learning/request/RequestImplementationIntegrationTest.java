package com.lighthouse.learning.request;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

import com.lighthouse.learning.platform.messaging.MessagingNames;
import com.lighthouse.learning.support.TestEvents;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class RequestImplementationIntegrationTest extends AbstractRequestIntegrationTest {

    private static final String EVENT_TYPE = "compliance.request.activity-linked";

    @Test
    void implementsOnlyAnApprovedRequestWithProgress() throws Exception {
        String pending = createRequest(FREE_COURSE);
        String rejected = createRequest(FREE_COURSE);
        decide(rejected, manager(), "REJECT", "MANAGER", 0, "key-rejected-1");
        String approved = createRequest(FREE_COURSE);
        approveThrough(approved, "TRAINING");
        decide(approved, training(), "APPROVE", "TRAINING", 1, "key-approved-1");
        String idleActivity = createRequest(FREE_COURSE);
        approveThrough(idleActivity, "TRAINING");
        decide(idleActivity, training(), "APPROVE", "TRAINING", 1, "key-idle-1");

        deliver(pending, "true", "100", "2.0");
        deliver(rejected, "true", "100", "2.0");
        deliver(idleActivity, "false", "0", "0");
        deliver(approved, "false", "40", "1.5");
        UUID repeated = deliver(approved, "true", "100", "2.0");
        deliver(approved, "true", "100", "2.0", repeated);
        deliver("REQ-UNKNOWN1", "true", "100", "2.0");

        await().atMost(Duration.ofSeconds(20)).untilAsserted(() -> assertThat(count("processed_event")).isEqualTo(6));
        assertThat(column(pending, "state")).isEqualTo("PENDING");
        assertThat(column(rejected, "state")).isEqualTo("REJECTED");
        assertThat(column(idleActivity, "state")).isEqualTo("APPROVED");
        assertThat(column(approved, "state")).isEqualTo("IMPLEMENTED");
        assertThat(notifications(EMPLOYEE, "REQUEST_IMPLEMENTED")).isEqualTo(1);
        assertThat(jdbc.queryForObject("""
                SELECT count(*) FROM learning.outbox_event WHERE payload LIKE '%"state":"IMPLEMENTED"%'
                """, Integer.class)).isEqualTo(1);
        view(approved, employee()).andExpect(jsonPath("$.state").value("IMPLEMENTED"));
    }

    private UUID deliver(String requestId, String completed, String progress, String hours) {
        return deliver(requestId, completed, progress, hours, UUID.randomUUID());
    }

    private UUID deliver(String requestId, String completed, String progress, String hours, UUID eventId) {
        String payload = """
                {"requestId":"%s","activityId":"ACT-1","provider":"SYNTHETIC","completed":%s,"progressPercent":%s,\
                "observedHours":%s,"activityDate":"2026-12-01"}""".formatted(requestId, completed, progress, hours);
        rabbit.send(MessagingNames.EVENTS_EXCHANGE, EVENT_TYPE, TestEvents.complianceEvent(eventId, EVENT_TYPE, Instant.now(), payload));
        return eventId;
    }
}
