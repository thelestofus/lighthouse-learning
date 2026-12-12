package com.lighthouse.learning.assignment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class AssignmentIntegrationTest extends AbstractAssignmentIntegrationTest {

    @Test
    void trainingAssignsMandatoryTrainingInBulkAndNotifiesEachPerson() throws Exception {
        bulk(training(), List.of(EMPLOYEE, OTHER_EMPLOYEE), PAID_COURSE, "MANDATORY", "2099-12-31")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.created.length()").value(2))
                .andExpect(jsonPath("$.skippedPersonIds.length()").value(0));

        assertThat(count("assignment")).isEqualTo(2);
        assertThat(outboxEvents("learning.assignment.created")).isEqualTo(2);
        assertThat(notifications(EMPLOYEE, "MANDATORY_ASSIGNED")).isEqualTo(1);
        assertThat(notifications(OTHER_EMPLOYEE, "MANDATORY_ASSIGNED")).isEqualTo(1);
        assertPersonalNotice(EMPLOYEE, "MANDATORY_ASSIGNED", employee());
    }

    @Test
    void skipsPeopleAlreadyAssignedTheSameCourseAndType() throws Exception {
        bulk(training(), List.of(EMPLOYEE), PAID_COURSE, "MANDATORY", "2099-12-31").andExpect(status().isCreated());

        bulk(training(), List.of(EMPLOYEE, OTHER_EMPLOYEE), PAID_COURSE, "MANDATORY", "2099-12-31")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.created.length()").value(1))
                .andExpect(jsonPath("$.skippedPersonIds[0]").value(EMPLOYEE.toString()));

        assertThat(count("assignment")).isEqualTo(2);
    }

    @Test
    void requiresATargetDateForMandatoryTraining() throws Exception {
        bulk(training(), List.of(EMPLOYEE), PAID_COURSE, "MANDATORY", null).andExpect(status().isBadRequest());

        assertThat(count("assignment")).isZero();
    }

    @Test
    void managerRecommendsToADirectReportAndGetsNotFoundForAnyoneElse() throws Exception {
        bulk(manager(), List.of(EMPLOYEE), PAID_COURSE, "RECOMMENDED", null).andExpect(status().isCreated());
        bulk(manager(), List.of(OTHER_EMPLOYEE), PAID_COURSE, "RECOMMENDED", null).andExpect(status().isNotFound());
        bulk(manager(), List.of(EMPLOYEE, OTHER_EMPLOYEE), FREE_COURSE, "MANDATORY", "2099-12-31").andExpect(status().isNotFound());

        assertThat(count("assignment")).isEqualTo(1);
        assertPersonalNotice(EMPLOYEE, "RECOMMENDATION_RECEIVED", employee());
    }

    @Test
    void employeesCannotAssign() throws Exception {
        bulk(employee(), List.of(EMPLOYEE), PAID_COURSE, "RECOMMENDED", null).andExpect(status().isForbidden());
    }

    @Test
    void employeeAcceptsOneRecommendationAndThenAllTheRest() throws Exception {
        bulk(manager(), List.of(EMPLOYEE), PAID_COURSE, "RECOMMENDED", null).andExpect(status().isCreated());
        bulk(manager(), List.of(EMPLOYEE), FREE_COURSE, "RECOMMENDED", null).andExpect(status().isCreated());
        List<String> ids = jdbc.queryForList("SELECT assignment_id FROM learning.assignment ORDER BY course_id", String.class);

        mockMvc.perform(post("/api/learning/assignments/" + ids.get(0) + "/accept").with(employee()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.state").value("ACCEPTED"))
                .andExpect(jsonPath("$.type").value("RECOMMENDED"));
        assertThat(states()).containsExactly("ACCEPTED", "ASSIGNED");

        acceptAll(employee(), ids).andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(2));

        assertThat(states()).containsExactly("ACCEPTED", "ACCEPTED");
        assertThat(jdbc.queryForList("SELECT DISTINCT type FROM learning.assignment", String.class)).containsExactly("RECOMMENDED");
    }

    @Test
    void anotherPersonCannotAcceptARecommendation() throws Exception {
        bulk(manager(), List.of(EMPLOYEE), PAID_COURSE, "RECOMMENDED", null).andExpect(status().isCreated());
        String id = jdbc.queryForObject("SELECT assignment_id FROM learning.assignment", String.class);

        mockMvc.perform(post("/api/learning/assignments/" + id + "/accept")
                .with(asUser("other.employee@example.invalid", "ROLE_EMPLOYEE"))).andExpect(status().isNotFound());
    }

    @Test
    void mandatoryAssignmentsCannotBeAccepted() throws Exception {
        bulk(training(), List.of(EMPLOYEE), PAID_COURSE, "MANDATORY", "2099-12-31").andExpect(status().isCreated());
        String id = jdbc.queryForObject("SELECT assignment_id FROM learning.assignment", String.class);

        mockMvc.perform(post("/api/learning/assignments/" + id + "/accept").with(employee())).andExpect(status().isConflict());
    }

    @Test
    void readsAreScopedToOwnTeamAndAll() throws Exception {
        bulk(training(), List.of(EMPLOYEE, OTHER_EMPLOYEE), PAID_COURSE, "RECOMMENDED", null).andExpect(status().isCreated());

        mockMvc.perform(get("/api/learning/assignments/mine").with(employee())).andExpect(status().isOk())
                .andExpect(jsonPath("$.totalItems").value(1)).andExpect(jsonPath("$.items[0].personId").value(EMPLOYEE.toString()));
        mockMvc.perform(get("/api/learning/assignments/team").with(manager())).andExpect(status().isOk())
                .andExpect(jsonPath("$.totalItems").value(1)).andExpect(jsonPath("$.items[0].personId").value(EMPLOYEE.toString()));
        mockMvc.perform(get("/api/learning/assignments").with(training())).andExpect(status().isOk())
                .andExpect(jsonPath("$.totalItems").value(2));
        mockMvc.perform(get("/api/learning/assignments").with(manager())).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/learning/assignments/mine")).andExpect(status().isUnauthorized());
    }

    @Test
    void replaysTheInitialLoadWithoutNotificationsAndIdempotently() {
        List<Map<String, String>> rows = List.of(
                row("A-IMP-1", "employee@example.invalid", PAID_COURSE, "Mandatory", "2099-12-31"),
                row("A-IMP-2", "employee@example.invalid", FREE_COURSE, "Recommendation", ""),
                row("A-IMP-3", "other.employee@example.invalid", FREE_COURSE, "Voluntary", ""),
                row("A-IMP-4", "employee@example.invalid", "C-NOPE", "Mandatory", "2099-12-31"));

        importDataset("TRAINING_ASSIGNMENTS", true, rows);
        awaitEvents(1);
        importDataset("TRAINING_ASSIGNMENTS", true, rows);
        awaitEvents(2);

        assertThat(count("assignment")).isEqualTo(2);
        assertThat(count("notification")).isZero();
        assertThat(outboxEvents("learning.assignment.created")).isEqualTo(2);
    }

    private List<String> states() {
        return jdbc.queryForList("SELECT state FROM learning.assignment ORDER BY course_id", String.class);
    }

    private static Map<String, String> row(String id, String email, String courseId, String type, String targetDate) {
        return Map.of("AssignmentID", id, "EmployeeEmail", email, "CourseID", courseId, "Type", type,
                "AssignedDate", "2026-11-20", "TargetDate", targetDate);
    }
}
