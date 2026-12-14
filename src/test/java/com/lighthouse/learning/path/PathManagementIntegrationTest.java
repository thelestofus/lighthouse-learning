package com.lighthouse.learning.path;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.lighthouse.learning.request.AbstractRequestIntegrationTest;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

class PathManagementIntegrationTest extends AbstractRequestIntegrationTest {

    private static final String PATHS = "/api/learning/paths";
    private static final String NEW_PATH = """
            {"title":"Onboarding","modules":[{"courseId":"C-FREE","mandatory":true},{"courseId":"C-PAID","mandatory":false}]}
            """;
    private static final String EDIT = """
            {"title":"Induction","revision":0,"modules":[{"courseId":"C-PAID","mandatory":true}]}
            """;

    private String create() throws Exception {
        String body = mockMvc.perform(post(PATHS).with(training()).contentType(MediaType.APPLICATION_JSON).content(NEW_PATH))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.revision").value(0))
                .andExpect(jsonPath("$.modules[0].courseId").value(FREE_COURSE))
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.pathId");
    }

    private MockHttpServletRequestBuilder assign(String id, UUID person, String date) {
        return post(PATHS + "/" + id + "/assignments").contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"personId":"%s","targetDate":"%s","revision":0}
                        """.formatted(person, date));
    }

    @Test
    void replaysCreationOnceWithoutAssigningAndRejectsDifferentPayloadsForTheSameKey() throws Exception {
        String key = "test-path-creation";
        String first = mockMvc.perform(post(PATHS).with(training()).header("Idempotency-Key", key)
                        .contentType(MediaType.APPLICATION_JSON).content(NEW_PATH))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        String id = JsonPath.read(first, "$.pathId");
        mockMvc.perform(post(PATHS).with(training()).header("Idempotency-Key", key)
                        .contentType(MediaType.APPLICATION_JSON).content(NEW_PATH))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.pathId").value(id))
                .andExpect(jsonPath("$.modules[1].mandatory").value(false));
        mockMvc.perform(post(PATHS).with(training()).header("Idempotency-Key", key)
                        .contentType(MediaType.APPLICATION_JSON).content(NEW_PATH.replace("Onboarding", "Other")))
                .andExpect(status().isConflict());
        assertThat(count("learning_path")).isOne();
        assertThat(count("path_assignment")).isZero();
    }

    @Test
    void assignsOnceAndPreservesTheOriginalDeadlineAndCompletionEvidence() throws Exception {
        String id = create();
        jdbc.update("INSERT INTO learning.module_completion VALUES (?, 'C-FREE', 'A1', '2025-01-01')", EMPLOYEE);
        mockMvc.perform(assign(id, EMPLOYEE, "2099-01-01").with(manager())).andExpect(status().isOk())
                .andExpect(jsonPath("$.created").value(true));
        mockMvc.perform(assign(id, EMPLOYEE, "2099-02-01").with(training())).andExpect(status().isOk())
                .andExpect(jsonPath("$.created").value(false)).andExpect(jsonPath("$.targetDate").value("2099-01-01"));
        mockMvc.perform(get(PATHS + "/mine").with(employee())).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].title").value("Onboarding")).andExpect(jsonPath("$[0].percent").value(100));
        mockMvc.perform(get(PATHS + "/catalogue").param("personId", EMPLOYEE.toString()).param("q", "BOARD").with(manager()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.items[0].percent").value(100))
                .andExpect(jsonPath("$.items[0].dueOn").value("2099-01-01"));
        assertThat(count("path_assignment")).isOne();
        assertThat(count("assignment")).isZero();
    }

    @Test
    void limitsManagersToDirectReportsAndReservesEditingForTraining() throws Exception {
        String id = create();
        mockMvc.perform(post(PATHS).with(manager()).contentType(MediaType.APPLICATION_JSON).content(NEW_PATH))
                .andExpect(status().isForbidden());
        mockMvc.perform(put(PATHS + "/" + id).with(manager()).contentType(MediaType.APPLICATION_JSON).content(EDIT))
                .andExpect(status().isForbidden());
        mockMvc.perform(get(PATHS + "/catalogue").param("personId", OTHER_EMPLOYEE.toString()).with(manager()))
                .andExpect(status().isNotFound());
        mockMvc.perform(assign(id, OTHER_EMPLOYEE, "2099-01-01").with(manager())).andExpect(status().isNotFound());
        mockMvc.perform(assign(id, EMPLOYEE, "2099-01-01").with(employee())).andExpect(status().isForbidden());
        mockMvc.perform(assign(id, EMPLOYEE, "2099-01-01").with(finance())).andExpect(status().isForbidden());
        mockMvc.perform(assign(id, EMPLOYEE, "2000-01-01").with(manager())).andExpect(status().isBadRequest());
        mockMvc.perform(assign(id, OTHER_EMPLOYEE, "2099-01-01").with(training())).andExpect(status().isOk());
        assertThat(count("path_assignment")).isOne();
    }

    @Test
    void updatesAssignedPathsAndRejectsStaleWrites() throws Exception {
        String id = create();
        mockMvc.perform(assign(id, EMPLOYEE, "2099-01-01").with(manager())).andExpect(status().isOk());
        mockMvc.perform(put(PATHS + "/" + id).with(training()).contentType(MediaType.APPLICATION_JSON).content(EDIT))
                .andExpect(status().isOk()).andExpect(jsonPath("$.revision").value(1));
        mockMvc.perform(put(PATHS + "/" + id).with(training()).contentType(MediaType.APPLICATION_JSON).content(EDIT))
                .andExpect(status().isConflict());
        mockMvc.perform(assign(id, OTHER_EMPLOYEE, "2099-01-01").with(training())).andExpect(status().isConflict());
        mockMvc.perform(get(PATHS + "/mine").with(employee())).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].title").value("Induction")).andExpect(jsonPath("$[0].modules.length()").value(1))
                .andExpect(jsonPath("$[0].modules[0].courseId").value(PAID_COURSE));
    }

    @Test
    void requiresDistinctActiveCoursesAndAtLeastOneMandatoryModule() throws Exception {
        mockMvc.perform(post(PATHS).with(training()).contentType(MediaType.APPLICATION_JSON).content(NEW_PATH.replace("true", "false")))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post(PATHS).with(training()).contentType(MediaType.APPLICATION_JSON).content(NEW_PATH.replace(PAID_COURSE, FREE_COURSE)))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post(PATHS).with(training()).contentType(MediaType.APPLICATION_JSON).content(NEW_PATH.replace(PAID_COURSE, "MISSING")))
                .andExpect(status().isConflict());
        assertThat(count("learning_path")).isZero();
    }
}
