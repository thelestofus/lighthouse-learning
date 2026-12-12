package com.lighthouse.learning.voice;

import static org.assertj.core.api.Assertions.assertThat;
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
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

class SpeechIntegrationTest extends AbstractIntegrationTest {

    private static final String PATH = "/api/learning/voice/speech";
    private static final String SPEECH = "/internal/voice/speech";
    private static final String AUDIO = "synthetic-mp3-audio";

    @Test
    void forwardsTheStrippedTextWithBothTokensAndTheCorrelationIdAndReturnsTheAudio() throws Exception {
        STUBS.reply(SPEECH, 200, AUDIO, Map.of());

        speak(employee(), "{\"text\":\"  Request R088 is waiting  \",\"language\":\"pt\"}")
                .andExpect(status().isOk())
                .andExpect(content().contentType("audio/mpeg"))
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(content().bytes(AUDIO.getBytes(StandardCharsets.UTF_8)));

        StubServices.Received forwarded = STUBS.received(SPEECH).get(0);
        assertThat(forwarded.header("Authorization")).isEqualTo("Bearer service-token");
        assertThat(forwarded.header("X-User-Authorization")).isEqualTo("Bearer token");
        assertThat(forwarded.header("X-Correlation-Id")).isEqualTo("corr-speech-1");
        assertThat(forwarded.header("Content-Type")).startsWith("application/json");
        assertThat(forwarded.body()).isEqualTo("{\"text\":\"Request R088 is waiting\",\"language\":\"pt\"}");
    }

    @ParameterizedTest
    @ValueSource(strings = {"ROLE_EMPLOYEE", "ROLE_MANAGER", "ROLE_TRAINING", "ROLE_FINANCE"})
    void acceptsEveryLighthouseRole(String role) throws Exception {
        STUBS.reply(SPEECH, 200, AUDIO, Map.of());

        speak(asUser("user@example.invalid", role), body("x".repeat(600), "en")).andExpect(status().isOk());

        assertThat(STUBS.received(SPEECH)).hasSize(1);
    }

    @Test
    void rejectsACallerWithoutToken() throws Exception {
        mockMvc.perform(post(PATH).contentType(MediaType.APPLICATION_JSON).content(body("Hello", "en")))
                .andExpect(status().isUnauthorized());

        assertThat(STUBS.received(SPEECH)).isEmpty();
    }

    @Test
    void rejectsAnAccountWithoutALighthouseRole() throws Exception {
        speak(asUser("operator", "ROLE_ADMIN"), body("Hello", "en")).andExpect(status().isForbidden());

        assertThat(STUBS.received(SPEECH)).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "{\"language\":\"en\"}",
        "{\"text\":\"\",\"language\":\"en\"}",
        "{\"text\":\"   \",\"language\":\"en\"}",
        "{\"text\":\"Hello\"}",
        "{\"text\":\"Hello\",\"language\":\"es\"}",
        "{\"text\":\"Hello\",\"language\":\"PT\"}",
        "{\"text\":\"Hello\",\"language\":\"\"}",
        "not-json"
    })
    void rejectsAnInvalidBody(String body) throws Exception {
        speak(employee(), body)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.type").value("https://lighthouse.local/problems/bad-request"));

        assertThat(STUBS.received(SPEECH)).isEmpty();
    }

    @Test
    void rejectsATextOverSixHundredCharacters() throws Exception {
        speak(employee(), body("x".repeat(601), "en")).andExpect(status().isBadRequest());

        assertThat(STUBS.received(SPEECH)).isEmpty();
    }

    @Test
    void mapsAnIntegrationsRateLimitToA429WithRetryAfter() throws Exception {
        STUBS.reply(SPEECH, 429, "{}", Map.of("Retry-After", "17"));

        speak(employee(), body("Hello", "en"))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().string("Retry-After", "17"))
                .andExpect(jsonPath("$.type").value("https://lighthouse.local/problems/rate-limited"));
    }

    @Test
    void mapsATextRejectedByIntegrationsToA400() throws Exception {
        STUBS.reply(SPEECH, 400, "{}", Map.of());

        speak(employee(), body("Hello", "en"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("The text could not be spoken."));
    }

    @ParameterizedTest
    @ValueSource(ints = {500, 503, 404})
    void mapsAnUnavailableIntegrationsToA503Problem(int upstreamStatus) throws Exception {
        STUBS.reply(SPEECH, upstreamStatus, "{}", Map.of());

        speak(employee(), body("Hello", "en"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.type").value("https://lighthouse.local/problems/voice-unavailable"));
    }

    @Test
    void mapsAnEmptyAnswerToA503Problem() throws Exception {
        STUBS.reply(SPEECH, 200, "", Map.of());

        speak(employee(), body("Hello", "en"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.type").value("https://lighthouse.local/problems/voice-unavailable"));
    }

    private ResultActions speak(RequestPostProcessor user, String body) throws Exception {
        return mockMvc.perform(post(PATH).with(user).header("X-Correlation-Id", "corr-speech-1")
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private static String body(String text, String language) {
        return "{\"text\":\"" + text + "\",\"language\":\"" + language + "\"}";
    }

    private static RequestPostProcessor employee() {
        return asUser("employee@example.invalid", "ROLE_EMPLOYEE");
    }
}
