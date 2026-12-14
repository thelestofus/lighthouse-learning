package com.lighthouse.learning.analytics;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.lighthouse.learning.support.AbstractIntegrationTest;
import com.lighthouse.learning.support.StubServices;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

class AnalyticsIntegrationTest extends AbstractIntegrationTest {

    private static final String REPORTS = "/api/learning/analytics/reports";
    private static final String UPSTREAM_REPORTS = "/internal/analytics/reports";
    private static final String UPSTREAM_REPORT = "/internal/analytics/reports/requests_pipeline";
    private static final String LIST = "{\"reports\":[{\"id\":\"requests_pipeline\",\"title\":\"Training requests\","
            + "\"description\":\"Training requests by stage, state, business unit, cost and month.\"}]}";
    private static final String REPORT = "{\"id\":\"requests_pipeline\",\"title\":\"Training requests\",\"dataAsOf\":\"2026-12-10\","
            + "\"from\":\"2026-01-01\",\"to\":\"2026-06-30\",\"charts\":[{\"id\":\"requests_by_stage\",\"type\":\"column\","
            + "\"title\":\"Open requests by stage\",\"unit\":\"count\",\"x\":\"stage\",\"y\":[\"requests\"],"
            + "\"rows\":[{\"stage\":\"MANAGER\",\"requests\":23}],\"truncated\":false}]}";

    @Test
    void forwardsTheListWithBothTokensAndTheCorrelationIdAndReturnsItUnchanged() throws Exception {
        STUBS.reply(UPSTREAM_REPORTS, 200, LIST, Map.of());

        call(REPORTS, asUser("finance@example.invalid", "ROLE_FINANCE"))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(content().json(LIST, true));

        StubServices.Received forwarded = STUBS.received(UPSTREAM_REPORTS).get(0);
        assertThat(forwarded.header("Authorization")).isEqualTo("Bearer service-token");
        assertThat(forwarded.header("X-User-Authorization")).isEqualTo("Bearer token");
        assertThat(forwarded.header("X-Correlation-Id")).isEqualTo("corr-analytics-1");
        assertThat(forwarded.query()).isNull();
    }

    @Test
    void forwardsTheReportAndItsPeriodAndReturnsTheBodyUnchanged() throws Exception {
        STUBS.reply(UPSTREAM_REPORT, 200, REPORT, Map.of());

        call(REPORTS + "/requests_pipeline?from=2026-01-01&to=2026-06-30", asUser("employee@example.invalid", "ROLE_EMPLOYEE"))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(content().json(REPORT, true));

        StubServices.Received forwarded = STUBS.received(UPSTREAM_REPORT).get(0);
        assertThat(forwarded.query()).isEqualTo("from=2026-01-01&to=2026-06-30");
        assertThat(forwarded.header("Authorization")).isEqualTo("Bearer service-token");
        assertThat(forwarded.header("X-User-Authorization")).isEqualTo("Bearer token");
        assertThat(forwarded.header("X-Correlation-Id")).isEqualTo("corr-analytics-1");
    }

    @Test
    void forwardsOnlyThePeriodBoundsThatWereGiven() throws Exception {
        STUBS.reply(UPSTREAM_REPORT, 200, REPORT, Map.of());

        call(REPORTS + "/requests_pipeline", asUser("manager@example.invalid", "ROLE_MANAGER")).andExpect(status().isOk());
        call(REPORTS + "/requests_pipeline?to=2026-06-30", asUser("training@example.invalid", "ROLE_TRAINING")).andExpect(status().isOk());

        assertThat(STUBS.received(UPSTREAM_REPORT)).extracting(StubServices.Received::query).containsExactly(null, "to=2026-06-30");
    }

    @Test
    void passesOnANotFoundReportWithTheUsualProblemAndNoDetailAboutWhy() throws Exception {
        STUBS.reply("/internal/analytics/reports/compliance_overview", 404, "{\"detail\":\"Resource not found.\"}", Map.of());

        call(REPORTS + "/compliance_overview", asUser("finance@example.invalid", "ROLE_FINANCE"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.detail").value("This report does not exist."));
    }

    @Test
    void passesOnAPeriodIntegrationsRefuses() throws Exception {
        STUBS.reply(UPSTREAM_REPORT, 400, "{\"detail\":\"from must not be after to\"}", Map.of());

        call(REPORTS + "/requests_pipeline?from=2026-03-01&to=2026-02-01", asUser("training@example.invalid", "ROLE_TRAINING"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("The report period is invalid."));
    }

    @ParameterizedTest
    @ValueSource(strings = {"?from=2026-1-01", "?to=31-12-2026", "?from=2026-01-01T00:00", "?to=today"})
    void rejectsADateOutsideTheIsoFormatWithoutCallingIntegrations(String query) throws Exception {
        call(REPORTS + "/requests_pipeline" + query, asUser("training@example.invalid", "ROLE_TRAINING")).andExpect(status().isBadRequest());

        assertThat(STUBS.received(UPSTREAM_REPORT)).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"Requests", "ab", "requests-pipeline", "abcdefghijklmnopqrstuvwxyzabcdefghijklmno"})
    void rejectsAnInvalidReportIdWithoutCallingIntegrations(String id) throws Exception {
        call(REPORTS + "/" + id, asUser("training@example.invalid", "ROLE_TRAINING")).andExpect(status().isBadRequest());

        assertThat(STUBS.received("/internal/analytics/reports/" + id)).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(ints = {401, 403, 500, 502, 503})
    void mapsOtherIntegrationsAnswersToTheMatchingProblem(int upstream) throws Exception {
        STUBS.reply(UPSTREAM_REPORT, upstream, "{}", Map.of());

        int expected = upstream == 403 ? 403 : 503;
        call(REPORTS + "/requests_pipeline", asUser("training@example.invalid", "ROLE_TRAINING")).andExpect(status().is(expected));
    }

    @Test
    void mapsAnUnavailableIntegrationsToTheAnalyticsProblem() throws Exception {
        STUBS.reply(UPSTREAM_REPORTS, 503, "{}", Map.of());

        call(REPORTS, asUser("training@example.invalid", "ROLE_TRAINING"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.type").value("https://lighthouse.local/problems/analytics-unavailable"))
                .andExpect(jsonPath("$.detail").value("Analytics are not available right now."));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "[]", "\"text\""})
    void mapsAnUnexpectedAnswerToA503(String answer) throws Exception {
        STUBS.reply(UPSTREAM_REPORT, 200, answer, Map.of());

        call(REPORTS + "/requests_pipeline", asUser("training@example.invalid", "ROLE_TRAINING")).andExpect(status().isServiceUnavailable());
    }

    @Test
    void rejectsACallerWithoutTokenAndAnAdministrator() throws Exception {
        mockMvc.perform(get(REPORTS)).andExpect(status().isUnauthorized());
        mockMvc.perform(get(REPORTS + "/requests_pipeline")).andExpect(status().isUnauthorized());
        call(REPORTS, asUser("operator", "ROLE_ADMIN")).andExpect(status().isForbidden());
        call(REPORTS + "/requests_pipeline", asUser("operator", "ROLE_ADMIN")).andExpect(status().isForbidden());

        assertThat(STUBS.received(UPSTREAM_REPORTS)).isEmpty();
        assertThat(STUBS.received(UPSTREAM_REPORT)).isEmpty();
    }

    private ResultActions call(String path, RequestPostProcessor user) throws Exception {
        return mockMvc.perform(get(path).with(user).header("X-Correlation-Id", "corr-analytics-1"));
    }
}
