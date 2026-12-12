package com.lighthouse.learning.catalog;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.lighthouse.learning.dataset.DatasetBatch;
import com.lighthouse.learning.dataset.DatasetRecord;
import com.lighthouse.learning.support.AbstractIntegrationTest;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

class CourseChangedEventIntegrationTest extends AbstractIntegrationTest {

    private static final String BASE = "/api/learning/catalog";

    private static final String EVENT_TYPE = "learning.course.changed";

    @Autowired
    private JsonMapper mapper;

    @Autowired
    private CatalogueImporter importer;

    @Test
    void publishesTheCourseWithItsDurationOnCreate() throws Exception {
        send(post(BASE), body("C-1", "Leadership Basics", "20")).andExpect(status().isCreated());

        List<JsonNode> events = changedEvents();
        assertThat(events).hasSize(1);
        JsonNode payload = events.get(0);
        assertThat(payload.propertyNames()).containsExactlyInAnyOrder("courseId", "title", "provider", "providerContentId", "category",
                "durationHours", "active");
        assertThat(payload.get("courseId").asString()).isEqualTo("C-1");
        assertThat(payload.get("title").asString()).isEqualTo("Leadership Basics");
        assertThat(payload.get("provider").asString()).isEqualTo("Provider One");
        assertThat(payload.get("providerContentId").asString()).isEqualTo("pc-1");
        assertThat(payload.get("category").asString()).isEqualTo("Safety");
        assertThat(payload.get("durationHours").decimalValue()).isEqualByComparingTo("20");
        assertThat(payload.get("active").asBoolean()).isTrue();
    }

    @Test
    void publishesTheNewDurationOnUpdateAndNullWhenItIsCleared() throws Exception {
        send(post(BASE), body("C-1", "Leadership Basics", "20")).andExpect(status().isCreated());
        send(put(BASE + "/C-1"), versioned(body(null, "Leadership Basics", "20.5"), 0)).andExpect(status().isOk());
        send(put(BASE + "/C-1"), versioned(body(null, "Leadership Basics", "null"), 1)).andExpect(status().isOk());

        List<JsonNode> events = changedEvents();
        assertThat(events).hasSize(3);
        assertThat(events.get(1).get("courseId").asString()).isEqualTo("C-1");
        assertThat(events.get(1).get("durationHours").decimalValue()).isEqualByComparingTo("20.5");
        assertThat(events.get(2).has("durationHours")).isTrue();
        assertThat(events.get(2).get("durationHours").isNull()).isTrue();
    }

    @Test
    void publishesTheInactiveCourseOnDeactivate() throws Exception {
        send(post(BASE), body("C-1", "Leadership Basics", "20")).andExpect(status().isCreated());
        mockMvc.perform(post(BASE + "/C-1/deactivate").with(training())).andExpect(status().isOk());

        List<JsonNode> events = changedEvents();
        assertThat(events).hasSize(2);
        assertThat(events.get(0).get("active").asBoolean()).isTrue();
        assertThat(events.get(1).get("courseId").asString()).isEqualTo("C-1");
        assertThat(events.get(1).get("durationHours").decimalValue()).isEqualByComparingTo("20");
        assertThat(events.get(1).get("active").asBoolean()).isFalse();
    }

    @Test
    void publishesNothingWhenTheCourseIsRejected() throws Exception {
        send(post(BASE), body("C-1", "Leadership Basics", "20")).andExpect(status().isCreated());
        send(post(BASE), body("C-1", "Duplicate", "30")).andExpect(status().isConflict());
        send(put(BASE + "/C-1"), versioned(body(null, "Stale", "30"), 5)).andExpect(status().isConflict());

        assertThat(changedEvents()).hasSize(1);
    }

    @Test
    void publishesNothingWhenTheCatalogueIsImported() {
        Map<String, String> row = Map.of("CourseID", "C-IMP", "Title", "Imported", "Provider", "Provider One", "Category", "Safety",
                "DurationHours", "8", "CostEUR", "10", "Active", "true", "ExternalURL", "https://courses.example.invalid/imp");
        importer.apply(new DatasetBatch("TRAINING_CATALOGUE", true, List.of(new DatasetRecord("C-IMP", 1, row))));

        assertThat(count("course")).isEqualTo(1);
        assertThat(changedEvents()).isEmpty();
    }

    private List<JsonNode> changedEvents() {
        return jdbc.queryForList("SELECT payload::text FROM learning.outbox_event WHERE event_type = ? ORDER BY created_at, id",
                String.class, EVENT_TYPE).stream().map(mapper::readTree).toList();
    }

    private ResultActions send(MockHttpServletRequestBuilder builder, String json) throws Exception {
        return mockMvc.perform(builder.with(training()).contentType(MediaType.APPLICATION_JSON).content(json));
    }

    private static String body(String id, String title, String duration) {
        return """
                {"courseId":%s,"title":"%s","provider":"Provider One","providerContentId":"pc-1","category":"Safety",\
                "durationHours":%s,"costEur":120.50,"active":true,"externalUrl":"https://courses.example.invalid/1"}"""
                .formatted(id == null ? "null" : "\"" + id + "\"", title, duration);
    }

    private static String versioned(String json, long version) {
        return json.replaceFirst("\\{", "{\"expectedVersion\":" + version + ",");
    }

    private static RequestPostProcessor training() {
        return asUser("training@example.invalid", "ROLE_TRAINING");
    }
}
