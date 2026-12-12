package com.lighthouse.learning.insight;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.lighthouse.learning.support.AbstractIntegrationTest;
import com.lighthouse.learning.support.StubServices;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

class InsightIntegrationTest extends AbstractIntegrationTest {

    private static final String SUMMARY = "/internal/ai/insights/sync-summary";
    private static final String READING = "/internal/ai/insights/certificate-reading";
    private static final String FACTS = "{\"language\":\"pt\",\"facts\":{\"kept\":1118,\"causes\":[{\"cause\":\"Job title\",\"count\":1100}]}}";
    private static final String ANSWER = "{\"subtitle\":\"Most changes come from job titles.\",\"insight\":\"1100 job titles changed.\"}";
    private static final byte[] PDF = "%PDF-1.4 synthetic".getBytes(StandardCharsets.US_ASCII);

    @Test
    void forwardsTheFactsWithBothTokensAndTheCorrelationIdAndReturnsTheInsight() throws Exception {
        STUBS.reply(SUMMARY, 200, ANSWER, Map.of());

        generate(training(), "sync-summary", FACTS)
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(content().json(ANSWER, true));

        StubServices.Received forwarded = STUBS.received(SUMMARY).get(0);
        assertThat(forwarded.header("Authorization")).isEqualTo("Bearer service-token");
        assertThat(forwarded.header("X-User-Authorization")).isEqualTo("Bearer token");
        assertThat(forwarded.header("X-Correlation-Id")).isEqualTo("corr-insight-1");
        assertThat(forwarded.header("Content-Type")).startsWith("application/json");
        assertThat(forwarded.body()).isEqualTo(FACTS);
    }

    @ParameterizedTest
    @ValueSource(ints = {400, 403, 404, 429, 500, 503})
    void mapsTheIntegrationsAnswerToTheMatchingProblem(int upstream) throws Exception {
        STUBS.reply(SUMMARY, upstream, "{}", Map.of("Retry-After", "9"));

        int expected = upstream >= 500 ? 503 : upstream;
        generate(training(), "sync-summary", FACTS).andExpect(status().is(expected));
    }

    @Test
    void mapsAnUnavailableIntegrationsToTheInsightProblem() throws Exception {
        STUBS.reply(SUMMARY, 503, "{}", Map.of());

        generate(training(), "sync-summary", FACTS)
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.type").value("https://lighthouse.local/problems/insight-unavailable"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "[]", "\"text\""})
    void mapsAnUnexpectedAnswerToA503(String answer) throws Exception {
        STUBS.reply(SUMMARY, 200, answer, Map.of());

        generate(training(), "sync-summary", FACTS).andExpect(status().isServiceUnavailable());
    }

    @ParameterizedTest
    @ValueSource(strings = {"Sync-Summary", "a", "sync_summary"})
    void rejectsAnInvalidKindWithoutCallingIntegrations(String kind) throws Exception {
        generate(training(), kind, FACTS).andExpect(status().isBadRequest());

        assertThat(STUBS.received("/internal/ai/insights/" + kind)).isEmpty();
    }

    @Test
    void rejectsFactsOverTheLimitWithoutCallingIntegrations() throws Exception {
        generate(training(), "sync-summary", "{\"language\":\"en\",\"facts\":{\"text\":\"" + "x".repeat(100_000) + "\"}}")
                .andExpect(status().isPayloadTooLarge());

        assertThat(STUBS.received(SUMMARY)).isEmpty();
    }

    @Test
    void rejectsACallerWithoutTokenAndAnAccountWithoutALighthouseRole() throws Exception {
        mockMvc.perform(post("/api/learning/insights/sync-summary").contentType(MediaType.APPLICATION_JSON).content(FACTS))
                .andExpect(status().isUnauthorized());
        generate(asUser("operator", "ROLE_ADMIN"), "sync-summary", FACTS).andExpect(status().isForbidden());

        assertThat(STUBS.received(SUMMARY)).isEmpty();
    }

    @Test
    void forwardsACertificateWithItsRealTypeAndReturnsTheReading() throws Exception {
        String reading = "{\"name\":\"ISTQB\",\"issuer\":\"ISTQB\",\"person\":null,\"obtained\":\"2024-02-03\",\"expires\":null}";
        STUBS.reply(READING, 200, reading, Map.of());

        read(asUser("employee@example.invalid", "ROLE_EMPLOYEE"), new MockMultipartFile("file", "mine.png", "image/png", PDF), "fr")
                .andExpect(status().isOk())
                .andExpect(content().json(reading, true));

        StubServices.Received forwarded = STUBS.received(READING).get(0);
        assertThat(forwarded.header("Content-Type")).startsWith("multipart/form-data");
        assertThat(forwarded.body()).contains("filename=\"certificate.pdf\"").contains("Content-Type: application/pdf").contains("fr");
    }

    @Test
    void rejectsACertificateThatIsNotADocumentOrAManagerReadingOne() throws Exception {
        read(asUser("employee@example.invalid", "ROLE_EMPLOYEE"), new MockMultipartFile("file", "a.txt", "text/plain", "hello".getBytes(StandardCharsets.UTF_8)), "en")
                .andExpect(status().isBadRequest());
        read(asUser("manager@example.invalid", "ROLE_MANAGER"), new MockMultipartFile("file", "a.pdf", "application/pdf", PDF), "en")
                .andExpect(status().isForbidden());
        read(asUser("employee@example.invalid", "ROLE_EMPLOYEE"), new MockMultipartFile("file", "a.pdf", "application/pdf", PDF), "de")
                .andExpect(status().isBadRequest());

        assertThat(STUBS.received(READING)).isEmpty();
    }

    @Test
    void readsAStoredCertificationOnlyForTraining() throws Exception {
        mockMvc.perform(get("/api/learning/certifications/CERT001/document-reading").param("language", "en")
                        .with(asUser("employee@example.invalid", "ROLE_EMPLOYEE")))
                .andExpect(status().isForbidden());

        assertThat(STUBS.received(READING)).isEmpty();
    }

    private ResultActions generate(RequestPostProcessor user, String kind, String body) throws Exception {
        return mockMvc.perform(post("/api/learning/insights/" + kind).with(user).header("X-Correlation-Id", "corr-insight-1")
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private ResultActions read(RequestPostProcessor user, MockMultipartFile file, String language) throws Exception {
        return mockMvc.perform(multipart("/api/learning/insights/certificate-reading").file(file).param("language", language).with(user));
    }

    private static RequestPostProcessor training() {
        return asUser("training@example.invalid", "ROLE_TRAINING");
    }
}
