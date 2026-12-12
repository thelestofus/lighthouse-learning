package com.lighthouse.learning.assignment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

class EnrolmentIntegrationTest extends AbstractAssignmentIntegrationTest {

    private static final String OBLIGATIONS_PATH = "/api/compliance/me/obligations";

    @Test
    void enrolsOnceWith201AndRepeatsWith200WithoutNewRowsEventsOrNotifications() throws Exception {
        enrol(employee(), FREE_COURSE)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.type").value("VOLUNTARY"))
                .andExpect(jsonPath("$.state").value("ACCEPTED"))
                .andExpect(jsonPath("$.personId").value(EMPLOYEE.toString()))
                .andExpect(jsonPath("$.assignedByPersonId").value(EMPLOYEE.toString()))
                .andExpect(jsonPath("$.courseId").value(FREE_COURSE))
                .andExpect(jsonPath("$.targetDate").doesNotExist());

        enrol(employee(), FREE_COURSE)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.type").value("VOLUNTARY"))
                .andExpect(jsonPath("$.state").value("ACCEPTED"));

        assertThat(count("assignment")).isEqualTo(1);
        assertThat(outboxEvents("learning.assignment.created")).isEqualTo(1);
        assertThat(count("notification")).isZero();
        assertThat(jdbc.queryForList("SELECT outcome FROM learning.audit_event WHERE action = 'assignment.enrol' ORDER BY occurred_at",
                String.class)).containsExactly("success", "replayed");
        assertThat(jdbc.queryForObject("SELECT assigned_date = current_date AND target_date IS NULL FROM learning.assignment",
                Boolean.class)).isTrue();
    }

    @Test
    void listsTheEnrolmentInMyAssignmentsButNeverAcceptsItAsARecommendation() throws Exception {
        enrol(employee(), FREE_COURSE).andExpect(status().isCreated());
        String assignmentId = jdbc.queryForObject("SELECT assignment_id FROM learning.assignment", String.class);

        mockMvc.perform(get("/api/learning/assignments/mine").with(employee()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalItems").value(1))
                .andExpect(jsonPath("$.items[0].type").value("VOLUNTARY"));
        acceptAll(employee(), List.of(assignmentId)).andExpect(status().isConflict())
                .andExpect(jsonPath("$.type").value("https://lighthouse.local/problems/not-acceptable"));
    }

    @Test
    void rejectsAPaidCourse() throws Exception {
        enrol(employee(), PAID_COURSE).andExpect(status().isConflict())
                .andExpect(jsonPath("$.type").value("https://lighthouse.local/problems/course-not-free"));

        assertThat(count("assignment")).isZero();
    }

    @Test
    void rejectsAnInactiveOrMissingCourse() throws Exception {
        insertCourse("C-OFF", "0.00", false);

        enrol(employee(), "C-OFF").andExpect(status().isConflict())
                .andExpect(jsonPath("$.type").value("https://lighthouse.local/problems/course-not-available"));
        enrol(employee(), "C-NOPE").andExpect(status().isConflict())
                .andExpect(jsonPath("$.type").value("https://lighthouse.local/problems/course-not-available"));
        assertThat(count("assignment")).isZero();
    }

    @Test
    void rejectsACourseThatIsMandatoryInLearning() throws Exception {
        bulk(training(), List.of(EMPLOYEE), FREE_COURSE, "MANDATORY", "2099-01-01").andExpect(status().isCreated());

        enrol(employee(), FREE_COURSE).andExpect(status().isConflict())
                .andExpect(jsonPath("$.type").value("https://lighthouse.local/problems/course-mandatory"));
        assertThat(count("assignment")).isEqualTo(1);
    }

    @Test
    void rejectsACourseThatComplianceReportsAsAnObligation() throws Exception {
        complianceReportsObligation(FREE_COURSE);

        enrol(employee(), FREE_COURSE).andExpect(status().isConflict())
                .andExpect(jsonPath("$.type").value("https://lighthouse.local/problems/course-mandatory"));
        assertThat(count("assignment")).isZero();
        assertThat(STUBS.received(OBLIGATIONS_PATH)).hasSize(1);
    }

    @Test
    void answers503AndWritesNothingWhenComplianceIsDown() throws Exception {
        STUBS.reply(OBLIGATIONS_PATH, 500, "{}", Map.of());

        enrol(employee(), FREE_COURSE).andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.type").value("https://lighthouse.local/problems/compliance-unavailable"));
        assertThat(count("assignment")).isZero();
        assertThat(outboxEvents("learning.assignment.created")).isZero();
    }

    @Test
    void doesNotCallComplianceOnARepeat() throws Exception {
        enrol(employee(), FREE_COURSE).andExpect(status().isCreated());
        enrol(employee(), FREE_COURSE).andExpect(status().isOk());

        assertThat(STUBS.received(OBLIGATIONS_PATH)).hasSize(1);
    }

    @Test
    void enforcesAuthenticationRolesAndTheBodyAndForwardsTheCallerToken() throws Exception {
        mockMvc.perform(post("/api/learning/enrolments").contentType(MediaType.APPLICATION_JSON)
                .content("{\"courseId\":\"%s\"}".formatted(FREE_COURSE))).andExpect(status().isUnauthorized());
        enrol(finance(), FREE_COURSE).andExpect(status().isForbidden());
        mockMvc.perform(post("/api/learning/enrolments").with(employee()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"courseId\":\" \"}")).andExpect(status().isBadRequest());
        enrol(manager(), FREE_COURSE).andExpect(status().isCreated())
                .andExpect(jsonPath("$.personId").value(MANAGER.toString()));
        assertThat(STUBS.received(OBLIGATIONS_PATH).get(0).header("Authorization")).startsWith("Bearer ");
    }

    @Test
    void doesNotAllowAssigningVoluntaryEnrolmentsInBulk() throws Exception {
        bulk(training(), List.of(EMPLOYEE), FREE_COURSE, "VOLUNTARY", null).andExpect(status().isBadRequest());
        assertThat(count("assignment")).isZero();
    }

    private ResultActions enrol(RequestPostProcessor user, String courseId) throws Exception {
        return mockMvc.perform(post("/api/learning/enrolments").with(user).contentType(MediaType.APPLICATION_JSON)
                .content("{\"courseId\":\"%s\"}".formatted(courseId)));
    }

    private static void complianceReportsObligation(String courseId) {
        STUBS.reply(OBLIGATIONS_PATH, 200, "{\"evidence\":[{\"id\":\"e1\",\"courseId\":\"%s\",\"completedOn\":\"2026-11-01\"}]}"
                .formatted(courseId), Map.of());
    }
}
