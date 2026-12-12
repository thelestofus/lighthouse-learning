package com.lighthouse.learning.voice;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.lighthouse.learning.support.AbstractIntegrationTest;
import com.lighthouse.learning.support.StubServices;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

class IntentIntegrationTest extends AbstractIntegrationTest {

    private static final String PATH = "/api/learning/voice/intent";
    private static final String INTENT = "/internal/voice/intent";
    private static final String OPTIONS = "[{\"id\":\"n1\",\"name\":\"Pedidos\"},{\"id\":\"b12\",\"name\":\"Cursos\"}]";

    @Test
    void forwardsTheStrippedCommandWithBothTokensAndTheCorrelationIdAndReturnsTheIntent() throws Exception {
        STUBS.reply(INTENT, 200, "{\"action\":\"press\",\"option\":\"n1\",\"text\":null}", Map.of());

        resolve(employee(), "{\"speech\":\"  abre os pedidos  \",\"options\":[{\"id\":\"n1\",\"name\":\" Pedidos \"},"
                + "{\"id\":\"b12\",\"name\":\"Cursos\"}]}")
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.APPLICATION_JSON))
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(content().json("{\"action\":\"press\",\"option\":\"n1\",\"text\":null}", true));

        StubServices.Received forwarded = STUBS.received(INTENT).get(0);
        assertThat(forwarded.header("Authorization")).isEqualTo("Bearer service-token");
        assertThat(forwarded.header("X-User-Authorization")).isEqualTo("Bearer token");
        assertThat(forwarded.header("X-Correlation-Id")).isEqualTo("corr-intent-1");
        assertThat(forwarded.header("Content-Type")).startsWith("application/json");
        assertThat(forwarded.body()).isEqualTo("{\"speech\":\"abre os pedidos\",\"options\":" + OPTIONS + "}");
    }

    @Test
    void returnsTheFieldAndTheWordsToTypeForAFill() throws Exception {
        STUBS.reply(INTENT, 200, "{\"action\":\"fill\",\"option\":\"n1\",\"text\":\"short AI courses\"}", Map.of());

        resolve(employee(), body("search for short AI courses", "[]"))
                .andExpect(status().isOk())
                .andExpect(content().json("{\"action\":\"fill\",\"option\":\"n1\",\"text\":\"short AI courses\"}", true));
    }

    @Test
    void returnsANullOptionAsIs() throws Exception {
        STUBS.reply(INTENT, 200, "{\"action\":\"none\",\"option\":null}", Map.of());

        resolve(employee(), body("hello", "[]"))
                .andExpect(status().isOk())
                .andExpect(content().json("{\"action\":\"none\",\"option\":null,\"text\":null}", true));
    }

    @ParameterizedTest
    @ValueSource(strings = {"ROLE_EMPLOYEE", "ROLE_MANAGER", "ROLE_TRAINING", "ROLE_FINANCE"})
    void acceptsEveryLighthouseRole(String role) throws Exception {
        STUBS.reply(INTENT, 200, "{\"action\":\"ask\",\"option\":null}", Map.of());

        resolve(asUser("user@example.invalid", role), body("x".repeat(500), options(80))).andExpect(status().isOk());

        assertThat(STUBS.received(INTENT)).hasSize(1);
    }

    @Test
    void rejectsACallerWithoutToken() throws Exception {
        mockMvc.perform(post(PATH).contentType(MediaType.APPLICATION_JSON).content(body("hello", OPTIONS)))
                .andExpect(status().isUnauthorized());

        assertThat(STUBS.received(INTENT)).isEmpty();
    }

    @Test
    void rejectsAnAccountWithoutALighthouseRole() throws Exception {
        resolve(asUser("operator", "ROLE_ADMIN"), body("hello", OPTIONS)).andExpect(status().isForbidden());

        assertThat(STUBS.received(INTENT)).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "{\"options\":[]}",
        "{\"speech\":\"\",\"options\":[]}",
        "{\"speech\":\"   \",\"options\":[]}",
        "{\"speech\":\"hello\"}",
        "{\"speech\":\"hello\",\"options\":[null]}",
        "{\"speech\":\"hello\",\"options\":[{\"name\":\"Pedidos\"}]}",
        "{\"speech\":\"hello\",\"options\":[{\"id\":\"N1\",\"name\":\"Pedidos\"}]}",
        "{\"speech\":\"hello\",\"options\":[{\"id\":\"n1234\",\"name\":\"Pedidos\"}]}",
        "{\"speech\":\"hello\",\"options\":[{\"id\":\"n1\",\"name\":\"  \"}]}",
        "{\"speech\":\"hello\",\"options\":[{\"id\":\"n1\"}]}",
        "not-json"
    })
    void rejectsAnInvalidBody(String body) throws Exception {
        resolve(employee(), body)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.type").value("https://lighthouse.local/problems/bad-request"));

        assertThat(STUBS.received(INTENT)).isEmpty();
    }

    @Test
    void rejectsASpeechOverFiveHundredCharacters() throws Exception {
        resolve(employee(), body("x".repeat(501), OPTIONS)).andExpect(status().isBadRequest());

        assertThat(STUBS.received(INTENT)).isEmpty();
    }

    @Test
    void rejectsMoreThanEightyOptions() throws Exception {
        resolve(employee(), body("hello", options(81))).andExpect(status().isBadRequest());

        assertThat(STUBS.received(INTENT)).isEmpty();
    }

    @Test
    void rejectsAnOptionNameOverOneHundredTwentyCharacters() throws Exception {
        resolve(employee(), body("hello", "[{\"id\":\"n1\",\"name\":\"" + "x".repeat(121) + "\"}]"))
                .andExpect(status().isBadRequest());

        assertThat(STUBS.received(INTENT)).isEmpty();
    }

    @Test
    void mapsAnIntegrationsRateLimitToA429WithRetryAfter() throws Exception {
        STUBS.reply(INTENT, 429, "{}", Map.of("Retry-After", "17"));

        resolve(employee(), body("hello", OPTIONS))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().string("Retry-After", "17"))
                .andExpect(jsonPath("$.type").value("https://lighthouse.local/problems/rate-limited"));
    }

    @Test
    void mapsACommandRejectedByIntegrationsToA400() throws Exception {
        STUBS.reply(INTENT, 400, "{}", Map.of());

        resolve(employee(), body("hello", OPTIONS))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("The command could not be understood."));
    }

    @ParameterizedTest
    @ValueSource(ints = {500, 503, 404})
    void mapsAnUnavailableIntegrationsToA503Problem(int upstreamStatus) throws Exception {
        STUBS.reply(INTENT, upstreamStatus, "{}", Map.of());

        resolve(employee(), body("hello", OPTIONS))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.type").value("https://lighthouse.local/problems/voice-unavailable"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "{}", "not-json"})
    void mapsAnUnexpectedAnswerToA503Problem(String answer) throws Exception {
        STUBS.reply(INTENT, 200, answer, Map.of());

        resolve(employee(), body("hello", OPTIONS))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.type").value("https://lighthouse.local/problems/voice-unavailable"));
    }

    private ResultActions resolve(RequestPostProcessor user, String body) throws Exception {
        return mockMvc.perform(post(PATH).with(user).header("X-Correlation-Id", "corr-intent-1")
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private static String body(String speech, String options) {
        return "{\"speech\":\"" + speech + "\",\"options\":" + options + "}";
    }

    private static String options(int count) {
        return IntStream.range(0, count)
                .mapToObj(index -> "{\"id\":\"o" + index + "\",\"name\":\"Option " + index + "\"}")
                .collect(Collectors.joining(",", "[", "]"));
    }

    private static RequestPostProcessor employee() {
        return asUser("employee@example.invalid", "ROLE_EMPLOYEE");
    }
}
