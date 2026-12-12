package com.lighthouse.learning.catalog;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.lighthouse.learning.support.AbstractIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

class CatalogIntegrationTest extends AbstractIntegrationTest {

    private static final String BASE = "/api/learning/catalog";

    @Test
    void createsUpdatesAndDeactivatesACourseWithAudit() throws Exception {
        send(post(BASE), training(), body("C-1", "Leadership Basics", "Provider One", "https://courses.example.invalid/1", true))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value("C-1"))
                .andExpect(jsonPath("$.costEur").value(120.5))
                .andExpect(jsonPath("$.version").value(0));
        send(post(BASE), training(), body("C-1", "Duplicate", "Provider One", "https://courses.example.invalid/1", true))
                .andExpect(status().isConflict());

        send(put(BASE + "/C-1"), training(), versioned(body(null, "Leadership Advanced", "Provider One", "https://courses.example.invalid/1", true), 0))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Leadership Advanced"))
                .andExpect(jsonPath("$.version").value(1));
        mockMvc.perform(post(BASE + "/C-1/deactivate").with(training()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(false));
        mockMvc.perform(get(BASE + "/C-1").with(employee())).andExpect(jsonPath("$.active").value(false));

        assertThat(jdbc.queryForList("SELECT action FROM learning.audit_event ORDER BY occurred_at", String.class))
                .containsExactly("catalog.create", "catalog.update", "catalog.deactivate");
    }

    @Test
    void roundTripsTheDescriptionOnCreateUpdateAndGet() throws Exception {
        String created = body("C-D", "Described", "Provider One", "https://courses.example.invalid/d", true);
        send(post(BASE), training(), described(created, "  First description  "))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.description").value("First description"));
        mockMvc.perform(get(BASE + "/C-D").with(employee()))
                .andExpect(jsonPath("$.description").value("First description"));

        send(put(BASE + "/C-D"), training(), versioned(described(created, "Second description"), 0))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.description").value("Second description"));
        mockMvc.perform(get(BASE + "/C-D").with(employee()))
                .andExpect(jsonPath("$.description").value("Second description"));

        send(put(BASE + "/C-D"), training(), versioned(described(created, "   "), 1))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.description").doesNotExist());
        send(post(BASE), training(), described(body("C-D2", "Too long", "Provider One", "https://courses.example.invalid/d", true),
                "d".repeat(4001))).andExpect(status().isBadRequest());
        send(post(BASE), training(), described(body("C-D3", "Max", "Provider One", "https://courses.example.invalid/d", true),
                "d".repeat(4000))).andExpect(status().isCreated());
    }

    @Test
    void validatesTheCourseAndTheRoles() throws Exception {
        send(post(BASE), training(), body("C-2", "No URL", "Provider One", null, true)).andExpect(status().isBadRequest());
        send(post(BASE), training(), body("C-2", "No provider", null, "https://courses.example.invalid/2", true))
                .andExpect(status().isBadRequest());
        send(post(BASE), training(), body("C-2", " ", "Provider One", "https://courses.example.invalid/2", true))
                .andExpect(status().isBadRequest());
        send(post(BASE), training(), body(null, "No id", "Provider One", "https://courses.example.invalid/2", true))
                .andExpect(status().isBadRequest());
        send(post(BASE), training(), body("C-2", "Inactive without URL", null, null, false)).andExpect(status().isCreated());
        send(post(BASE), employee(), body("C-3", "Forbidden", "Provider One", "https://courses.example.invalid/3", true))
                .andExpect(status().isForbidden());
        send(put(BASE + "/C-2"), manager(), versioned(body(null, "Forbidden", null, null, false), 0)).andExpect(status().isForbidden());
        send(put(BASE + "/C-MISSING"), training(), versioned(body(null, "Missing", null, null, false), 0)).andExpect(status().isNotFound());
        mockMvc.perform(post(BASE + "/C-2/deactivate").with(employee())).andExpect(status().isForbidden());
        mockMvc.perform(get(BASE)).andExpect(status().isUnauthorized());
        mockMvc.perform(get(BASE + "/C-MISSING").with(employee())).andExpect(status().isNotFound());
        mockMvc.perform(get(BASE).param("size", "101").with(employee())).andExpect(status().isBadRequest());
        mockMvc.perform(get(BASE).param("size", "0").with(employee())).andExpect(status().isBadRequest());
    }

    @Test
    void requiresTheExpectedVersionToUpdateACourse() throws Exception {
        send(post(BASE), training(), body("C-V", "Versioned", "Provider One", "https://courses.example.invalid/v", true))
                .andExpect(status().isCreated());

        send(put(BASE + "/C-V"), training(), body(null, "No version", "Provider One", "https://courses.example.invalid/v", true))
                .andExpect(status().isBadRequest());
        send(put(BASE + "/C-V"), training(), versioned(body(null, "Stale", "Provider One", "https://courses.example.invalid/v", true), 5))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.type").value("https://lighthouse.local/problems/state-changed"))
                .andExpect(jsonPath("$.course.version").value(0));

        assertThat(jdbc.queryForObject("SELECT title FROM learning.course WHERE course_id = 'C-V'", String.class)).isEqualTo("Versioned");
    }

    @Test
    void limitsTheSearchParametersAndTheCourseFields() throws Exception {
        mockMvc.perform(get(BASE).param("q", "x".repeat(101)).with(employee())).andExpect(status().isBadRequest());
        mockMvc.perform(get(BASE).param("q", "x".repeat(100)).with(employee())).andExpect(status().isOk());
        mockMvc.perform(get(BASE).param("provider", "x".repeat(51)).with(employee())).andExpect(status().isBadRequest());
        mockMvc.perform(get(BASE).param("provider", "x".repeat(50)).with(employee())).andExpect(status().isOk());

        send(post(BASE), training(), body("C-" + "9".repeat(39), "Long id", "Provider One", "https://courses.example.invalid/1", true))
                .andExpect(status().isBadRequest());
        send(post(BASE), training(), body("C-L1", "t".repeat(301), "Provider One", "https://courses.example.invalid/1", true))
                .andExpect(status().isBadRequest());
        send(post(BASE), training(), body("C-L2", "Long provider", "p".repeat(101), "https://courses.example.invalid/1", true))
                .andExpect(status().isBadRequest());
        send(post(BASE), training(), body("C-L3", "Long url", "Provider One", "https://courses.example.invalid/" + "u".repeat(2000), true))
                .andExpect(status().isBadRequest());
        send(post(BASE), training(), body("C-L4", "t".repeat(300), "Provider One", "https://courses.example.invalid/1", true))
                .andExpect(status().isCreated());
    }

    @Test
    void treatsLikeWildcardsInTheSearchAsLiteralText() throws Exception {
        send(post(BASE), training(), body("C-P", "Discount 100% Safety", "Provider One", "https://courses.example.invalid/p", true));
        send(post(BASE), training(), body("C-U", "Safety_Basics", "Provider One", "https://courses.example.invalid/u", true));
        send(post(BASE), training(), body("C-X", "Safety Xasics", "Provider One", "https://courses.example.invalid/x", true));

        mockMvc.perform(get(BASE).param("q", "%").with(employee()))
                .andExpect(jsonPath("$.totalItems").value(1))
                .andExpect(jsonPath("$.items[0].id").value("C-P"));
        mockMvc.perform(get(BASE).param("q", "y_b").with(employee()))
                .andExpect(jsonPath("$.totalItems").value(1))
                .andExpect(jsonPath("$.items[0].id").value("C-U"));
        mockMvc.perform(get(BASE).param("q", "\\").with(employee())).andExpect(jsonPath("$.totalItems").value(0));
    }

    @Test
    void searchesAndPaginatesTheCatalog() throws Exception {
        send(post(BASE), training(), body("C-A", "Alpha Safety", "Provider One", "https://courses.example.invalid/a", true));
        send(post(BASE), training(), body("C-B", "Beta Safety", "Provider Two", "https://courses.example.invalid/b", true));
        send(post(BASE), training(), body("C-C", "Gamma Archive", null, null, false));

        mockMvc.perform(get(BASE).param("q", "SAFETY").with(employee()))
                .andExpect(jsonPath("$.totalItems").value(2))
                .andExpect(jsonPath("$.items[0].id").value("C-A"));
        mockMvc.perform(get(BASE).param("provider", "provider two").with(manager()))
                .andExpect(jsonPath("$.totalItems").value(1))
                .andExpect(jsonPath("$.items[0].id").value("C-B"));
        mockMvc.perform(get(BASE).param("active", "false").with(training()))
                .andExpect(jsonPath("$.totalItems").value(1))
                .andExpect(jsonPath("$.items[0].id").value("C-C"));
        mockMvc.perform(get(BASE).param("size", "2").param("page", "1").with(employee()))
                .andExpect(jsonPath("$.totalItems").value(3))
                .andExpect(jsonPath("$.items.length()").value(1));
        mockMvc.perform(get(BASE).with(asUser("finance@example.invalid", "ROLE_FINANCE"))).andExpect(status().isForbidden());
    }

    @Test
    void usageIsTrainingOnlyAndCountsEachLinkedPathOnce() throws Exception {
        send(post(BASE), training(), body("C-1", "Course", "Provider", "https://example.invalid", true))
                .andExpect(status().isCreated());
        jdbc.update("insert into learning.learning_path values ('PATH', 'Path one')");
        jdbc.update("insert into learning.learning_path_module values ('PATH','M1','C-1',true,1), ('PATH','M2','C-1',false,2)");
        jdbc.update("""
                insert into learning.training_request (request_id, requester_person_id, course_id, request_date,
                    cost_eur, currency, paid, justification, state, created_at, updated_at, version)
                values ('R1', gen_random_uuid(), 'C-1', current_date, 10, 'EUR', true, 'Training', 'PENDING', now(), now(), 0)
                """);
        jdbc.update("""
                insert into learning.assignment (assignment_id, person_id, course_id, type, assigned_date, state, created_at, version)
                values ('A1', gen_random_uuid(), 'C-1', 'VOLUNTARY', current_date, 'ACCEPTED', now(), 0)
                """);
        mockMvc.perform(get(BASE + "/C-1/usage").with(training())).andExpect(status().isOk())
                .andExpect(jsonPath("$.paths.length()").value(1)).andExpect(jsonPath("$.paths[0]").value("Path one"))
                .andExpect(jsonPath("$.requests").value(1)).andExpect(jsonPath("$.mandatory").value(0))
                .andExpect(jsonPath("$.voluntary").value(1));
        mockMvc.perform(get(BASE + "/missing/usage").with(training())).andExpect(status().isNotFound());
        mockMvc.perform(get(BASE + "/C-1/usage").with(employee())).andExpect(status().isForbidden());
    }

    private ResultActions send(MockHttpServletRequestBuilder builder,
            RequestPostProcessor user, String json) throws Exception {
        return mockMvc.perform(builder.with(user).contentType(MediaType.APPLICATION_JSON).content(json));
    }

    private static String body(String id, String title, String provider, String url, boolean active) {
        return """
                {"courseId":%s,"title":"%s","provider":%s,"providerContentId":"pc-1","category":"Safety","durationHours":2.5,\
                "costEur":120.50,"active":%s,"externalUrl":%s}"""
                .formatted(quoted(id), title, quoted(provider), active, quoted(url));
    }

    private static String versioned(String json, long version) {
        return json.replaceFirst("\\{", "{\"expectedVersion\":" + version + ",");
    }

    private static String described(String json, String description) {
        return json.replaceFirst("\\{", "{\"description\":\"" + description + "\",");
    }

    private static String quoted(String value) {
        return value == null ? "null" : "\"" + value + "\"";
    }

    private static RequestPostProcessor training() {
        return asUser("training@example.invalid", "ROLE_TRAINING");
    }

    private static RequestPostProcessor employee() {
        return asUser("employee@example.invalid", "ROLE_EMPLOYEE");
    }

    private static RequestPostProcessor manager() {
        return asUser("manager@example.invalid", "ROLE_MANAGER");
    }
}
