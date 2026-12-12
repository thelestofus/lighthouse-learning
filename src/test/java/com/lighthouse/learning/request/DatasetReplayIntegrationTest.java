package com.lighthouse.learning.request;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import com.jayway.jsonpath.JsonPath;
import com.lighthouse.learning.platform.messaging.MessagingNames;
import com.lighthouse.learning.support.TestEvents;
import java.math.BigDecimal;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.Message;

class DatasetReplayIntegrationTest extends AbstractRequestIntegrationTest {

    private static final String EVENT_TYPE = "compliance.dataset.imported";

    @Test
    void replaysRequestsAndApprovalsWithoutNotificationsAndIdempotently() {
        List<Map<String, String>> requests = List.of(
                request("REQ-PAID0001", "employee@example.invalid", "C-IMPORTED", "250.00"),
                request("REQ-FREE0001", "employee@example.invalid", FREE_COURSE, "0"),
                request("REQ-UNKNOWNP", "nobody@example.invalid", FREE_COURSE, "0"),
                request("REQ-UNKNOWNC", "employee@example.invalid", "C-NOPE", "0"));
        List<Map<String, String>> approvals = List.of(
                approval("APP-3", "REQ-PAID0001", "3", "Finance", "Approved"),
                approval("APP-2", "REQ-PAID0001", "2", "Training", "Approved"),
                approval("APP-1", "REQ-PAID0001", "1", "Manager", "Approved"),
                approval("APP-4", "REQ-FREE0001", "1", "Manager", "Rejected"),
                approval("APP-5", "REQ-FREE0001", "2", "Training", "Approved"));

        deliver("TRAINING_CATALOGUE", true, List.of(course("C-IMPORTED", "Imported Course", "250.00", "true", "https://c.example.invalid/i"),
                course("C-BROKEN", "Broken Active Course", "10", "true", "")));
        awaitProcessed(1);
        deliver("TRAINING_REQUESTS", true, requests);
        awaitProcessed(2);
        deliver("TRAINING_APPROVALS", true, approvals);
        awaitProcessed(3);

        assertThat(jdbc.queryForList("SELECT course_id FROM learning.course WHERE course_id LIKE 'C-%' ORDER BY course_id", String.class))
                .containsExactly("C-FREE", "C-IMPORTED", "C-PAID");
        assertThat(column("REQ-PAID0001", "state")).isEqualTo("APPROVED");
        assertThat(column("REQ-PAID0001", "paid")).isEqualTo("true");
        assertThat(column("REQ-FREE0001", "state")).isEqualTo("REJECTED");
        assertThat(count("training_request")).isEqualTo(2);
        assertThat(count("approval_decision")).isEqualTo(4);
        assertThat(count("notification")).isZero();
        int outboxBefore = count("outbox_event");

        deliver("TRAINING_CATALOGUE", false, List.of(course("C-IMPORTED", "Imported Course", "250.00", "true", "https://c.example.invalid/i")));
        deliver("TRAINING_REQUESTS", true, requests);
        deliver("TRAINING_APPROVALS", true, approvals);
        awaitProcessed(6);

        assertThat(count("training_request")).isEqualTo(2);
        assertThat(count("approval_decision")).isEqualTo(4);
        assertThat(count("outbox_event")).isEqualTo(outboxBefore);
        assertThat(column("REQ-PAID0001", "version")).isEqualTo("3");
        assertThat(jdbc.queryForObject("SELECT version FROM learning.course WHERE course_id = 'C-IMPORTED'", Long.class)).isZero();
    }

    @Test
    void notifiesWhenTheLoadIsNotInitial() {
        deliver("TRAINING_REQUESTS", false, List.of(request("REQ-LIVE0001", "employee@example.invalid", PAID_COURSE, "100.00")));
        awaitProcessed(1);
        assertThat(notifications(MANAGER, "APPROVAL_PENDING")).isEqualTo(1);

        deliver("TRAINING_APPROVALS", false, List.of(approval("APP-L1", "REQ-LIVE0001", "1", "Manager", "Approved")));
        awaitProcessed(2);

        assertThat(notifications(TRAINING, "APPROVAL_PENDING")).isEqualTo(1);
        assertThat(column("REQ-LIVE0001", "stage")).isEqualTo("TRAINING");
    }

    @Test
    void countsSkippedRecordsAndKeepsReimportedApprovalsUnchanged() {
        List<Map<String, String>> requests = List.of(
                request("REQ-COUNT001", "employee@example.invalid", PAID_COURSE, "100.00"),
                request("REQ-COUNT002", "nobody@example.invalid", PAID_COURSE, "100.00"),
                request("REQ-COUNT003", "employee@example.invalid", "C-NOPE", "100.00"));
        List<Map<String, String>> approvals = List.of(
                approval("APP-C1", "REQ-COUNT001", "1", "Manager", "Approved"),
                approval("APP-C5", "REQ-COUNT001", "5", "Training", "Approved"),
                approval("APP-C9", "REQ-UNKNOWN9", "1", "Manager", "Approved"));

        deliver("TRAINING_REQUESTS", true, requests);
        deliver("TRAINING_APPROVALS", true, approvals);
        awaitProcessed(2);
        deliver("TRAINING_APPROVALS", true, approvals);
        awaitProcessed(3);

        assertThat(importCounts("request.import")).containsExactly(Map.of("applied", "1", "skipped", "2"));
        assertThat(importCounts("approval.import")).containsExactly(Map.of("applied", "2", "skipped", "1"),
                Map.of("applied", "0", "skipped", "1"));
        assertThat(count("approval_decision")).isEqualTo(2);
    }

    @Test
    void keepsAnEditedDescriptionWhenTheCatalogueIsImportedAgain() {
        deliver("TRAINING_CATALOGUE", true, List.of(course("C-DESCRIBED", "Described", "0", "true", "https://c.example.invalid/d")));
        awaitProcessed(1);
        jdbc.update("UPDATE learning.course SET description = 'Edited by Training' WHERE course_id = 'C-DESCRIBED'");

        deliver("TRAINING_CATALOGUE", false, List.of(course("C-DESCRIBED", "Described again", "0", "true", "https://c.example.invalid/d")));
        awaitProcessed(2);

        assertThat(jdbc.queryForMap("SELECT title, description FROM learning.course WHERE course_id = 'C-DESCRIBED'"))
                .containsEntry("title", "Described again").containsEntry("description", "Edited by Training");
    }

    @Test
    void rejectsACatalogueRowWithoutCostInsteadOfDefaultingToZero() {
        Map<String, String> noCost = Map.of("CourseID", "C-NOCOST", "Provider", "Provider One", "Title", "No cost",
                "Active", "true", "ExternalURL", "https://c.example.invalid/n");

        deliver("TRAINING_CATALOGUE", true, List.of(noCost, course("C-COST", "With cost", "0", "true", "https://c.example.invalid/c")));
        awaitProcessed(1);

        assertThat(jdbc.queryForList("SELECT course_id FROM learning.course WHERE course_id IN ('C-NOCOST', 'C-COST')", String.class))
                .containsExactly("C-COST");
        assertThat(importCounts("catalog.import")).containsExactly(Map.of("applied", "1", "rejected_missing_cost", "1"));
    }

    @Test
    void importsACatalogueRowWithSixDecimalsInTheDuration() {
        Map<String, String> precise = new HashMap<>(course("C-PRECISE", "Precise duration", "10.50", "true", "https://c.example.invalid/p"));
        precise.put("DurationHours", "7.015389");

        deliver("TRAINING_CATALOGUE", true, List.of(precise));
        awaitProcessed(1);

        assertThat(jdbc.queryForObject("SELECT duration_hours FROM learning.course WHERE course_id = 'C-PRECISE'", BigDecimal.class))
                .isEqualByComparingTo("7.015389");
        assertThat(importCounts("catalog.import")).containsExactly(Map.of("applied", "1"));
    }

    @Test
    void roundsACatalogueDurationBeyondSixDecimalsAndAppliesAnAssignmentToIt() {
        Map<String, String> longDuration = new HashMap<>(course("C-LONG", "Long duration", "10.50", "true", "https://c.example.invalid/l"));
        longDuration.put("DurationHours", "0.4166666666666667");
        Map<String, String> assignment = Map.of("AssignmentID", "A-LONG-1", "EmployeeEmail", "employee@example.invalid",
                "CourseID", "C-LONG", "Type", "Mandatory", "AssignedDate", "2026-11-20", "TargetDate", "2099-12-31");

        deliver("TRAINING_CATALOGUE", true, List.of(longDuration));
        awaitProcessed(1);
        deliver("TRAINING_ASSIGNMENTS", true, List.of(assignment));
        awaitProcessed(2);

        assertThat(jdbc.queryForObject("SELECT duration_hours FROM learning.course WHERE course_id = 'C-LONG'", BigDecimal.class))
                .isEqualByComparingTo("0.416667");
        assertThat(importCounts("catalog.import")).containsExactly(Map.of("applied", "1"));
        assertThat(jdbc.queryForList("SELECT course_id FROM learning.assignment", String.class)).containsExactly("C-LONG");
    }

    @Test
    void sendsADatasetWithoutImporterToTheDeadLetterQueueAndLeavesNoProcessedRow() {
        UUID eventId = UUID.randomUUID();

        rabbit.send(MessagingNames.EVENTS_EXCHANGE, EVENT_TYPE,
                TestEvents.datasetImported(eventId, "SUPPLEMENTARY_ACTIVITY", true, List.of(Map.of("ActivityID", "ACT-1"))));

        Message dead = await().atMost(Duration.ofSeconds(30))
                .until(() -> rabbit.receive(MessagingNames.COMPLIANCE_EVENTS_DEAD_LETTER_QUEUE), Objects::nonNull);
        assertThat(dead.getMessageProperties().getMessageId()).isEqualTo(eventId.toString());
        assertThat(count("processed_event")).isZero();
    }

    private void deliver(String datasetType, boolean initialLoad, List<Map<String, String>> rows) {
        rabbit.send(MessagingNames.EVENTS_EXCHANGE, EVENT_TYPE,
                TestEvents.datasetImported(UUID.randomUUID(), datasetType, initialLoad, rows));
    }

    private List<Map<String, String>> importCounts(String action) {
        return jdbc.queryForList("SELECT details FROM learning.audit_event WHERE action = ? ORDER BY occurred_at", String.class, action)
                .stream()
                .map(details -> JsonPath.<Map<String, String>>read(details, "$"))
                .toList();
    }

    private void awaitProcessed(int events) {
        await().atMost(Duration.ofSeconds(20)).untilAsserted(() -> assertThat(count("processed_event")).isEqualTo(events));
    }

    private static Map<String, String> course(String id, String title, String cost, String active, String url) {
        return Map.of("CourseID", id, "Provider", "Provider One", "ProviderContentID", "content-" + id, "Title", title,
                "Category", "Category", "DurationHours", "3.5", "CostEUR", cost, "Active", active, "ExternalURL", url);
    }

    private static Map<String, String> request(String id, String email, String courseId, String cost) {
        return Map.of("RequestID", id, "EmployeeEmail", email, "CourseID", courseId, "RequestDate", "2026-11-01",
                "CostEUR", cost, "Currency", "EUR", "State", "Approved", "Justification", "Synthetic justification");
    }

    private static Map<String, String> approval(String id, String requestId, String sequence, String role, String decision) {
        return Map.of("ApprovalID", id, "RequestID", requestId, "Sequence", sequence, "Role", role, "Decision", decision,
                "DecisionDate", "2026-11-02");
    }
}
