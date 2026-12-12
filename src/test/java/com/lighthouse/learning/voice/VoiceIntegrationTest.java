package com.lighthouse.learning.voice;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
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
import org.springframework.test.web.servlet.request.MockMultipartHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

class VoiceIntegrationTest extends AbstractIntegrationTest {

    private static final String PATH = "/api/learning/voice/transcriptions";
    private static final String TRANSCRIPTIONS = "/internal/voice/transcriptions";
    private static final byte[] AUDIO = "synthetic-webm-audio".getBytes(StandardCharsets.UTF_8);
    private static final String VOCABULARY = "R088, CERT005, Synthetic Course";

    @Test
    void forwardsTheAudioWithBothTokensAndTheCorrelationIdAndReturnsTheText() throws Exception {
        STUBS.reply(TRANSCRIPTIONS, 200, "{\"text\":\"Approve request R088\"}", Map.of());

        transcribe(employee(), audio("audio/webm;codecs=opus", AUDIO), "pt", VOCABULARY)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.text").value("Approve request R088"));

        StubServices.Received forwarded = STUBS.received(TRANSCRIPTIONS).get(0);
        assertThat(forwarded.header("Authorization")).isEqualTo("Bearer service-token");
        assertThat(forwarded.header("X-User-Authorization")).isEqualTo("Bearer token");
        assertThat(forwarded.header("X-Correlation-Id")).isEqualTo("corr-voice-1");
        assertThat(forwarded.header("Content-Type")).startsWith("multipart/form-data");
        assertThat(forwarded.body())
                .contains("Content-Disposition: form-data; name=\"audio\"; filename=\"audio\"")
                .contains("Content-Type: audio/webm\r\n")
                .contains("synthetic-webm-audio")
                .contains("name=\"language\"").contains("\r\n\r\npt\r\n")
                .contains("name=\"vocabulary\"").contains(VOCABULARY)
                .doesNotContain("clip.webm")
                .doesNotContain("codecs");
    }

    @Test
    void leavesTheVocabularyOutWhenItIsBlank() throws Exception {
        STUBS.reply(TRANSCRIPTIONS, 200, "{\"text\":\"\"}", Map.of());

        transcribe(finance(), audio("audio/wav", AUDIO), "en", " ")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.text").value(""));

        assertThat(STUBS.received(TRANSCRIPTIONS).get(0).body()).doesNotContain("name=\"vocabulary\"");
    }

    @Test
    void rejectsACallerWithoutToken() throws Exception {
        mockMvc.perform(multipart(PATH).file(audio("audio/webm", AUDIO)).param("language", "en"))
                .andExpect(status().isUnauthorized());

        assertThat(STUBS.received(TRANSCRIPTIONS)).isEmpty();
    }

    @Test
    void rejectsAnAccountWithoutALighthouseRole() throws Exception {
        transcribe(asUser("operator", "ROLE_ADMIN"), audio("audio/webm", AUDIO), "en", null)
                .andExpect(status().isForbidden());

        assertThat(STUBS.received(TRANSCRIPTIONS)).isEmpty();
    }

    @Test
    void forwardsAutoSoTheLanguageIsDetected() throws Exception {
        STUBS.reply(TRANSCRIPTIONS, 200, "{\"text\":\"Farol, abre os pedidos\"}", Map.of());

        transcribe(employee(), audio("audio/webm", AUDIO), "auto", null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.text").value("Farol, abre os pedidos"));

        assertThat(STUBS.received(TRANSCRIPTIONS).get(0).body()).contains("name=\"language\"").contains("\r\n\r\nauto\r\n");
    }

    @ParameterizedTest
    @ValueSource(strings = {"de", "PT", ""})
    void rejectsAnUnsupportedLanguage(String language) throws Exception {
        transcribe(employee(), audio("audio/webm", AUDIO), language, null)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.type").value("https://lighthouse.local/problems/bad-request"));

        assertThat(STUBS.received(TRANSCRIPTIONS)).isEmpty();
    }

    @Test
    void rejectsAMissingLanguage() throws Exception {
        mockMvc.perform(multipart(PATH).file(audio("audio/webm", AUDIO)).with(employee()))
                .andExpect(status().isBadRequest());
    }

    @Test
    void rejectsAVocabularyOverOneThousandCharacters() throws Exception {
        transcribe(employee(), audio("audio/webm", AUDIO), "en", "x".repeat(1001)).andExpect(status().isBadRequest());

        assertThat(STUBS.received(TRANSCRIPTIONS)).isEmpty();
    }

    @Test
    void rejectsAnEmptyAudio() throws Exception {
        transcribe(employee(), audio("audio/webm", new byte[0]), "en", null)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("The audio is required."));

        assertThat(STUBS.received(TRANSCRIPTIONS)).isEmpty();
    }

    @Test
    void rejectsAMissingAudio() throws Exception {
        mockMvc.perform(multipart(PATH).param("language", "en").with(employee())).andExpect(status().isBadRequest());
    }

    @Test
    void rejectsARequestThatIsNotMultipart() throws Exception {
        mockMvc.perform(post(PATH).with(employee()).contentType(MediaType.APPLICATION_JSON).content("{\"language\":\"en\"}"))
                .andExpect(status().isBadRequest());
    }

    @ParameterizedTest
    @ValueSource(strings = {"audio/flac", "text/plain", "application/octet-stream"})
    void rejectsAnUnsupportedAudioType(String contentType) throws Exception {
        transcribe(employee(), audio(contentType, AUDIO), "en", null)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("The audio type is not supported."));

        assertThat(STUBS.received(TRANSCRIPTIONS)).isEmpty();
    }

    @Test
    void acceptsAnAudioOfExactlyTwoMebibytes() throws Exception {
        STUBS.reply(TRANSCRIPTIONS, 200, "{\"text\":\"ok\"}", Map.of());

        transcribe(manager(), audio("audio/ogg", new byte[2 * 1024 * 1024]), "fr", null).andExpect(status().isOk());
    }

    @Test
    void rejectsAnAudioOverTwoMebibytesWith413() throws Exception {
        transcribe(training(), audio("audio/mp4", new byte[2 * 1024 * 1024 + 1]), "es", null)
                .andExpect(status().isContentTooLarge())
                .andExpect(jsonPath("$.type").value("https://lighthouse.local/problems/payload-too-large"));

        assertThat(STUBS.received(TRANSCRIPTIONS)).isEmpty();
    }

    @Test
    void mapsAnIntegrationsRateLimitToA429WithRetryAfter() throws Exception {
        STUBS.reply(TRANSCRIPTIONS, 429, "{}", Map.of("Retry-After", "17"));

        transcribe(employee(), audio("audio/webm", AUDIO), "en", null)
                .andExpect(status().isTooManyRequests())
                .andExpect(header().string("Retry-After", "17"))
                .andExpect(jsonPath("$.type").value("https://lighthouse.local/problems/rate-limited"));
    }

    @Test
    void mapsAnAudioRejectedByIntegrationsToA400() throws Exception {
        STUBS.reply(TRANSCRIPTIONS, 400, "{}", Map.of());

        transcribe(employee(), audio("audio/webm", AUDIO), "en", null)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("The audio could not be transcribed."));
    }

    @ParameterizedTest
    @ValueSource(ints = {500, 503, 404})
    void mapsAnUnavailableIntegrationsToA503Problem(int upstreamStatus) throws Exception {
        STUBS.reply(TRANSCRIPTIONS, upstreamStatus, "{}", Map.of());

        transcribe(employee(), audio("audio/webm", AUDIO), "en", null)
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.type").value("https://lighthouse.local/problems/voice-unavailable"));
    }

    @Test
    void mapsAnAnswerWithoutTextToA503Problem() throws Exception {
        STUBS.reply(TRANSCRIPTIONS, 200, "{}", Map.of());

        transcribe(employee(), audio("audio/webm", AUDIO), "en", null).andExpect(status().isServiceUnavailable());
    }

    private static MockMultipartFile audio(String contentType, byte[] content) {
        return new MockMultipartFile("audio", "clip.webm", contentType, content);
    }

    private ResultActions transcribe(RequestPostProcessor user, MockMultipartFile audio, String language, String vocabulary)
            throws Exception {
        MockMultipartHttpServletRequestBuilder request = multipart(PATH).file(audio);
        request.param("language", language);
        if (vocabulary != null) {
            request.param("vocabulary", vocabulary);
        }
        return mockMvc.perform(request.with(user).header("X-Correlation-Id", "corr-voice-1"));
    }

    private static RequestPostProcessor employee() {
        return asUser("employee@example.invalid", "ROLE_EMPLOYEE");
    }

    private static RequestPostProcessor manager() {
        return asUser("manager@example.invalid", "ROLE_MANAGER");
    }

    private static RequestPostProcessor training() {
        return asUser("training@example.invalid", "ROLE_TRAINING");
    }

    private static RequestPostProcessor finance() {
        return asUser("finance@example.invalid", "ROLE_FINANCE");
    }
}
