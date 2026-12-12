package com.lighthouse.learning.request;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

class RequestMandatoryIntegrationTest extends AbstractRequestIntegrationTest {

    private static final String OBLIGATIONS_PATH = "/api/compliance/me/obligations";

    @Test
    void rejectsACourseWithALearningMandatoryAssignment() throws Exception {
        jdbc.update("""
                INSERT INTO learning.assignment (assignment_id, person_id, course_id, type, assigned_by_person_id, assigned_date,
                    target_date, state, created_at, version)
                VALUES ('ASG-TEST0001', ?, ?, 'MANDATORY', ?, current_date, current_date + 30, 'ASSIGNED', now(), 0)
                """, EMPLOYEE, PAID_COURSE, TRAINING);

        request(PAID_COURSE).andExpect(status().isConflict())
                .andExpect(jsonPath("$.type").value("https://lighthouse.local/problems/course-mandatory"));

        assertThat(count("training_request")).isZero();
    }

    @Test
    void rejectsACourseComplianceReportsAsAnObligationEvenWhenCompleted() throws Exception {
        STUBS.reply(OBLIGATIONS_PATH, 200, """
                {"todo":[],"completed":[{"id":"%s"}],"evidence":[{"id":"e1","courseId":"%s","completedOn":"2026-11-01"}]}"""
                .formatted(PAID_COURSE, PAID_COURSE), Map.of());

        request(PAID_COURSE).andExpect(status().isConflict())
                .andExpect(jsonPath("$.type").value("https://lighthouse.local/problems/course-mandatory"));

        assertThat(count("training_request")).isZero();
        assertThat(STUBS.received(OBLIGATIONS_PATH).get(0).header("Authorization")).startsWith("Bearer ");
    }

    @Test
    void stillCreatesARequestForAPaidCourseThatIsNotMandatory() throws Exception {
        STUBS.reply(OBLIGATIONS_PATH, 200, "{\"evidence\":[{\"id\":\"e1\",\"courseId\":\"C-OTHER\"}]}", Map.of());

        request(PAID_COURSE).andExpect(status().isCreated())
                .andExpect(jsonPath("$.state").value("PENDING"));

        assertThat(count("training_request")).isEqualTo(1);
    }

    @Test
    void createsTheRequestWhenComplianceHasNoResultForThePerson() throws Exception {
        STUBS.reply(OBLIGATIONS_PATH, 404, "{}", Map.of());

        request(PAID_COURSE).andExpect(status().isCreated());

        assertThat(count("training_request")).isEqualTo(1);
    }

    @Test
    void answers503AndCreatesNoRequestWhenComplianceIsDown() throws Exception {
        STUBS.reply(OBLIGATIONS_PATH, 503, "{}", Map.of());

        request(PAID_COURSE).andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.type").value("https://lighthouse.local/problems/compliance-unavailable"));

        assertThat(count("training_request")).isZero();
        assertThat(outboxEvents("learning.request.changed")).isZero();
    }

    private ResultActions request(String courseId) throws Exception {
        return mockMvc.perform(post("/api/learning/requests").with(employee()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"courseId\":\"%s\",\"justification\":\"Needed for the role\"}".formatted(courseId)));
    }
}
