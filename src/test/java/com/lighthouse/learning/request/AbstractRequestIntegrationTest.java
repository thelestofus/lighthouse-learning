package com.lighthouse.learning.request;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.lighthouse.learning.platform.messaging.MessagingNames;
import com.lighthouse.learning.support.AbstractIntegrationTest;
import com.lighthouse.learning.support.TestEvents;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

public abstract class AbstractRequestIntegrationTest extends AbstractIntegrationTest {

    protected static final UUID EMPLOYEE = UUID.fromString("00000000-0000-0000-0000-0000000000e1");
    protected static final UUID MANAGER = UUID.fromString("00000000-0000-0000-0000-0000000000a1");
    protected static final UUID TRAINING = UUID.fromString("00000000-0000-0000-0000-0000000000b2");
    protected static final UUID FINANCE = UUID.fromString("00000000-0000-0000-0000-0000000000c3");
    protected static final UUID OTHER_MANAGER = UUID.fromString("00000000-0000-0000-0000-0000000000a2");
    protected static final UUID OTHER_EMPLOYEE = UUID.fromString("00000000-0000-0000-0000-0000000000e2");
    protected static final UUID ORPHAN = UUID.fromString("00000000-0000-0000-0000-0000000000f1");
    protected static final String PAID_COURSE = "C-PAID";
    protected static final String FREE_COURSE = "C-FREE";

    @BeforeEach
    void seedScenario() {
        insertPerson(MANAGER, "manager@example.invalid", null);
        insertPerson(OTHER_MANAGER, "other.manager@example.invalid", null);
        insertPerson(EMPLOYEE, "employee@example.invalid", MANAGER);
        insertPerson(OTHER_EMPLOYEE, "other.employee@example.invalid", OTHER_MANAGER);
        insertPerson(TRAINING, "training@example.invalid", null);
        insertPerson(FINANCE, "finance@example.invalid", null);
        insertPerson(ORPHAN, "orphan@example.invalid", null);
        insertCourse(PAID_COURSE, "100.00", true);
        insertCourse(FREE_COURSE, "0.00", true);
        jdbc.update("INSERT INTO learning.approver (stage, person_id) VALUES ('TRAINING', ?), ('FINANCE', ?)", TRAINING, FINANCE);
    }

    protected static RequestPostProcessor employee() {
        return asUser("employee@example.invalid", "ROLE_EMPLOYEE");
    }

    protected static RequestPostProcessor manager() {
        return asUser("manager@example.invalid", "ROLE_MANAGER");
    }

    protected static RequestPostProcessor otherManager() {
        return asUser("other.manager@example.invalid", "ROLE_MANAGER");
    }

    protected static RequestPostProcessor training() {
        return asUser("training@example.invalid", "ROLE_TRAINING");
    }

    protected static RequestPostProcessor finance() {
        return asUser("finance@example.invalid", "ROLE_FINANCE");
    }

    protected void insertPerson(UUID personId, String emailKey, UUID managerId) {
        jdbc.update("""
                INSERT INTO learning.person_directory (person_id, email_key, display_name, active, primary_bu, manager_person_id,
                    run_id, updated_at)
                VALUES (?, ?, ?, true, 'BU1', ?, ?, now())
                """, personId, emailKey, "Person " + emailKey.substring(0, emailKey.indexOf('@')), managerId, UUID.randomUUID());
    }

    protected void insertCourse(String courseId, String cost, boolean active) {
        jdbc.update("""
                INSERT INTO learning.course (course_id, provider, provider_content_id, title, category, duration_hours, cost_eur,
                    active, external_url, version)
                VALUES (?, 'Provider One', ?, ?, 'Category', 2.50, ?::numeric, ?, 'https://courses.example.invalid/c', 0)
                """, courseId, "content-" + courseId, "Course " + courseId, cost, active);
    }

    protected String createRequest(String courseId) throws Exception {
        String response = mockMvc.perform(post("/api/learning/requests").with(employee()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"courseId\":\"%s\",\"justification\":\"Needed for the role\"}".formatted(courseId)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(response, "$.id");
    }

    protected ResultActions decide(String requestId, RequestPostProcessor user, String decision, String stage, long version,
            String idempotencyKey) throws Exception {
        return mockMvc.perform(post("/api/learning/requests/" + requestId + "/decisions").with(user)
                .header("Idempotency-Key", idempotencyKey)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"decision\":\"%s\",\"comment\":\"ok\",\"expectedStage\":\"%s\",\"expectedVersion\":%d}"
                        .formatted(decision, stage, version)));
    }

    protected ResultActions view(String requestId, RequestPostProcessor user) throws Exception {
        return mockMvc.perform(get("/api/learning/requests/" + requestId).with(user));
    }

    protected void approveThrough(String requestId, String lastStage) throws Exception {
        String[] stages = {"MANAGER", "TRAINING", "FINANCE"};
        RequestPostProcessor[] users = {manager(), training(), finance()};
        for (int index = 0; index < stages.length; index++) {
            if (stages[index].equals(lastStage)) {
                return;
            }
            decide(requestId, users[index], "APPROVE", stages[index], index, "key-" + stages[index] + "-" + requestId)
                    .andExpect(status().isOk());
        }
    }

    protected String column(String requestId, String column) {
        return jdbc.queryForObject("SELECT " + column + "::text FROM learning.training_request WHERE request_id = ?",
                String.class, requestId);
    }

    protected int notifications(UUID recipient, String type) {
        Integer total = jdbc.queryForObject(
                "SELECT count(*) FROM learning.notification WHERE recipient_person_id = ? AND type = ?", Integer.class,
                recipient, type);
        return total == null ? 0 : total;
    }

    protected List<String> inboxTypes(RequestPostProcessor login) throws Exception {
        String response = mockMvc.perform(get("/api/learning/notifications").param("size", "100").with(login))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return JsonPath.read(response, "$.items[*].type");
    }

    protected void assertPersonalNotice(UUID recipient, String type, RequestPostProcessor login) throws Exception {
        assertThat(notifications(recipient, type)).isEqualTo(1);
        assertThat(jdbc.queryForObject(
                "SELECT count(*) FROM learning.notification WHERE recipient_person_id = ? AND type = ? AND recipient_role IS NULL",
                Integer.class, recipient, type)).isEqualTo(1);
        assertThat(inboxTypes(login)).containsOnlyOnce(type);
    }

    protected void importDataset(String datasetType, boolean initialLoad, List<Map<String, String>> rows) {
        rabbit.send(MessagingNames.EVENTS_EXCHANGE, "compliance.dataset.imported",
                TestEvents.datasetImported(UUID.randomUUID(), datasetType, initialLoad, rows));
    }

    protected void awaitEvents(int events) {
        await().atMost(Duration.ofSeconds(20)).untilAsserted(() -> assertThat(count("processed_event")).isEqualTo(events));
    }

    protected int outboxEvents(String eventType) {
        Integer total = jdbc.queryForObject("SELECT count(*) FROM learning.outbox_event WHERE event_type = ?", Integer.class,
                eventType);
        return total == null ? 0 : total;
    }
}
