package com.lighthouse.learning.admin;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.lighthouse.learning.support.AbstractIntegrationTest;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import tools.jackson.databind.json.JsonMapper;

class AiPromptIntegrationTest extends AbstractIntegrationTest {

    private static final String PROMPT = "/api/learning/admin/ai/prompt";
    private static final String UPSTREAM_SECTIONS = "/internal/ai/prompt-sections";
    private static final List<String> KEYS = List.of("identity", "rules", "actions", "investigation", "catalog", "formatting",
            "follow-ups", "example");
    private static final String SECTIONS = """
            [{"key":"identity","title":"Identity","condition":"always","extra":true},
             {"key":"actions","title":"Actions","condition":"action tools"}]
            """;

    @Autowired
    private JsonMapper mapper;

    @Test
    void seedsTheFirstRevisionWithTheTrimmedTextOfEachPart() throws IOException {
        Map<String, Object> seed = jdbc.queryForMap("SELECT parts::text AS parts, published_by FROM learning.ai_prompt WHERE revision = 1");
        Map<String, Object> parts = JsonPath.read((String) seed.get("parts"), "$");

        assertThat(seed).containsEntry("published_by", "system");
        assertThat(parts.keySet()).containsExactlyInAnyOrderElementsOf(KEYS);
        for (String key : KEYS) {
            assertThat(parts.get(key)).as(key).isEqualTo(seedFile(key));
        }
        assertThat((String) parts.get("identity")).contains("\n\nThe person asking has the role {{role}}.");
        assertThat((String) parts.get("investigation")).contains(
                "the next deadline is the earliest deadline among rows in state DUE_SOON or OPEN",
                "Report At Risk and Non-Compliant separately and never merge them",
                "never call an action tool unless the person asks to accept",
                "An empty result and unavailable data are different answers");
        assertThat((String) parts.get("actions")).contains(
                "\n- When the person asks to mark all notifications as read, call mark_notifications_read without ids.\n");
    }

    @Test
    void seedsTheApplicationLabelsOfTheStatesAndMentionsButtonsOnlyForProposals() {
        Map<String, Object> parts = JsonPath.read((String) jdbc.queryForMap("SELECT parts::text AS parts FROM learning.ai_prompt WHERE revision = 1").get("parts"), "$");

        assertThat((String) parts.get("formatting")).contains(
                "OVERDUE and NON_COMPLIANT as Non-Compliant, DUE_SOON and AT_RISK as At Risk, OPEN and COMPLIANT as Compliant",
                "Keep At Risk and Non-Compliant apart.");
        assertThat((String) parts.get("rules"))
                .contains("Mention buttons below the answer only when you return a proposal")
                .doesNotContain("let them decide");
    }

    @Test
    void seedsChartGuidanceAndOffersBuildChartToTheRolesThatQueryData() {
        Map<String, Object> parts = JsonPath.read((String) jdbc.queryForMap("SELECT parts::text AS parts FROM learning.ai_prompt WHERE revision = 1").get("parts"), "$");

        assertThat((String) parts.get("formatting")).contains("call {{chartTool}} once per chart", "such as [[chart:c1]], alone on its own line",
                "if it refuses again, show a table instead.");
        assertThat(jdbc.queryForList("""
                SELECT DISTINCT role FROM learning.ai_role_policy
                WHERE published_by = 'system' AND (settings -> 'tools') ? 'build_chart' AND (settings -> 'tools') ? 'run_sql'
                """, String.class)).contains("manager", "training", "finance");
    }

    @Test
    void seedsReportGuidanceAndOffersBuildReportToEveryRoleThatQueriesData() {
        Map<String, Object> parts = JsonPath.read((String) jdbc.queryForMap("SELECT parts::text AS parts FROM learning.ai_prompt WHERE revision = 1").get("parts"), "$");

        assertThat((String) parts.get("formatting")).contains(
                "- For a report or dashboard on one of the topics of {{reportTool}}, call {{reportTool}} first with the report that fits",
                "- After {{reportTool}}, call {{chartTool}} only for what its report does not cover.",
                "do not rebuild the charts {{reportTool}} lists as skipped.\n- A report or dashboard built with {{chartTool}} has 3 to 6 charts");
        assertThat(jdbc.queryForList("""
                SELECT p.role FROM learning.ai_role_policy p
                WHERE p.revision = (SELECT max(revision) FROM learning.ai_role_policy WHERE role = p.role)
                  AND p.published_by = 'system' AND (p.settings -> 'tools') ? 'build_report' AND (p.settings -> 'tools') ? 'build_chart'
                ORDER BY p.role
                """, String.class)).containsExactly("employee", "finance", "manager", "training");
    }

    @Test
    void letsTheAssistantSuggestCatalogueCoursesAndMentionLimitedAccessOnlyWithoutRows() {
        Map<String, Object> parts = JsonPath.read((String) jdbc.queryForMap("SELECT parts::text AS parts FROM learning.ai_prompt WHERE revision = 1").get("parts"), "$");

        assertThat((String) parts.get("investigation"))
                .contains("choose from analytics.courses yourself", "say that it is your suggestion")
                .doesNotContain("only display what recommendations returns");
        assertThat((String) parts.get("rules"))
                .contains("Say that your access is limited only when the tools returned no row about the person asked about.")
                .doesNotContain("say that your access is limited to the rows you were given");
    }

    @Test
    void returnsTheSectionsAndTheRevisionsLatestFirst() throws Exception {
        STUBS.reply(UPSTREAM_SECTIONS, 200, SECTIONS, Map.of());

        mockMvc.perform(get(PROMPT).with(admin()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sections.length()").value(2))
                .andExpect(jsonPath("$.sections[0].key").value("identity"))
                .andExpect(jsonPath("$.sections[0].title").value("Identity"))
                .andExpect(jsonPath("$.sections[0].condition").value("always"))
                .andExpect(jsonPath("$.sections[0].extra").doesNotExist())
                .andExpect(jsonPath("$.sections[0].defaultText").doesNotExist())
                .andExpect(jsonPath("$.revisions.length()").value(1))
                .andExpect(jsonPath("$.revisions[0].revision").value(1))
                .andExpect(jsonPath("$.revisions[0].publishedBy").value("system"))
                .andExpect(jsonPath("$.revisions[0].publishedAt").exists())
                .andExpect(jsonPath("$.revisions[0].parts.identity").value(seedFile("identity")))
                .andExpect(jsonPath("$.revisions[0].parts.follow-ups").value(seedFile("follow-ups")));
        assertThat(STUBS.received(UPSTREAM_SECTIONS).get(0).header("Authorization")).isEqualTo("Bearer service-token");
        assertThat(STUBS.received(UPSTREAM_SECTIONS).get(0).header("X-User-Authorization")).isNull();
    }

    @Test
    void publishesTheNextRevisionAndKeepsEmptyParts() throws Exception {
        STUBS.reply(UPSTREAM_SECTIONS, 200, SECTIONS, Map.of());
        Map<String, String> parts = parts();
        parts.put("identity", "You are the edited assistant.");
        parts.put("example", "");

        publish(1, parts)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sections.length()").value(2))
                .andExpect(jsonPath("$.revisions.length()").value(2))
                .andExpect(jsonPath("$.revisions[0].revision").value(2))
                .andExpect(jsonPath("$.revisions[0].publishedBy").value("operator"))
                .andExpect(jsonPath("$.revisions[0].parts.identity").value("You are the edited assistant."))
                .andExpect(jsonPath("$.revisions[0].parts.example").value(""))
                .andExpect(jsonPath("$.revisions[0].parts.rules").value("Rules text"))
                .andExpect(jsonPath("$.revisions[1].revision").value(1))
                .andExpect(jsonPath("$.revisions[1].parts.identity").value(seedFile("identity")));

        assertThat(jdbc.queryForObject("SELECT parts ->> 'identity' FROM learning.ai_prompt WHERE revision = 2", String.class))
                .isEqualTo("You are the edited assistant.");
    }

    @Test
    void rejectsAStaleRevisionWithTheConflictProblem() throws Exception {
        STUBS.reply(UPSTREAM_SECTIONS, 200, SECTIONS, Map.of());
        publish(1, parts()).andExpect(status().isOk());

        publish(1, parts())
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.type").value("https://lighthouse.local/problems/conflict"))
                .andExpect(jsonPath("$.detail").value("Reload the published base prompt before saving."));
        publish(7, parts()).andExpect(status().isConflict());

        assertThat(count("ai_prompt")).isEqualTo(2);
    }

    @Test
    void rejectsAnUnknownKey() throws Exception {
        Map<String, String> parts = parts();
        parts.put("persona", "x");

        publish(1, parts)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("The base prompt must contain exactly the known sections."));
        assertThat(count("ai_prompt")).isEqualTo(1);
    }

    @Test
    void rejectsAMissingKey() throws Exception {
        Map<String, String> parts = parts();
        parts.remove("example");

        publish(1, parts)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("The base prompt must contain exactly the known sections."));
        assertThat(count("ai_prompt")).isEqualTo(1);
    }

    @Test
    void rejectsAPartLongerThan8000Characters() throws Exception {
        Map<String, String> parts = parts();
        parts.put("rules", "x".repeat(8_001));

        publish(1, parts).andExpect(status().isBadRequest());
        parts.put("rules", "x".repeat(8_000));
        STUBS.reply(UPSTREAM_SECTIONS, 200, SECTIONS, Map.of());
        publish(1, parts).andExpect(status().isOk());
    }

    @Test
    void rejectsAMissingRevisionOrParts() throws Exception {
        mockMvc.perform(put(PROMPT).with(admin()).contentType(MediaType.APPLICATION_JSON).content("{\"revision\":1}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(put(PROMPT).with(admin()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"parts\":" + mapper.writeValueAsString(parts()) + "}")).andExpect(status().isBadRequest());
    }

    @Test
    void publishesNothingWhenTheSectionsAreUnavailable() throws Exception {
        STUBS.reply(UPSTREAM_SECTIONS, 500, "{}", Map.of());

        publish(1, parts()).andExpect(status().isServiceUnavailable());

        assertThat(count("ai_prompt")).isEqualTo(1);
    }

    @Test
    void restrictsTheBasePromptToAdmins() throws Exception {
        String body = "{\"revision\":1,\"parts\":" + mapper.writeValueAsString(parts()) + "}";
        mockMvc.perform(get(PROMPT)).andExpect(status().isUnauthorized());
        mockMvc.perform(put(PROMPT).contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isUnauthorized());
        mockMvc.perform(get(PROMPT).with(asUser("t@example.invalid", "ROLE_TRAINING"))).andExpect(status().isForbidden());
        mockMvc.perform(put(PROMPT).with(asUser("e@example.invalid", "ROLE_EMPLOYEE")).contentType(MediaType.APPLICATION_JSON)
                .content(body)).andExpect(status().isForbidden());
        assertThat(STUBS.received(UPSTREAM_SECTIONS)).isEmpty();
        assertThat(count("ai_prompt")).isEqualTo(1);
    }

    private ResultActions publish(int revision, Map<String, String> parts) throws Exception {
        return mockMvc.perform(put(PROMPT).with(admin()).contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(Map.of("revision", revision, "parts", parts))));
    }

    private static Map<String, String> parts() {
        Map<String, String> parts = new LinkedHashMap<>();
        KEYS.forEach(key -> parts.put(key, key.equals("rules") ? "Rules text" : "Text of " + key));
        return parts;
    }

    private static String seedFile(String key) throws IOException {
        try (InputStream input = AiPromptIntegrationTest.class.getResourceAsStream("/prompt-seed/" + key + ".md")) {
            return new String(input.readAllBytes(), StandardCharsets.UTF_8).strip();
        }
    }

    private static RequestPostProcessor admin() {
        return asUser("operator", "ROLE_ADMIN");
    }
}
