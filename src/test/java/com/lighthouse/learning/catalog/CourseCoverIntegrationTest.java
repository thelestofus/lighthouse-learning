package com.lighthouse.learning.catalog;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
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
import java.util.Arrays;
import java.util.Base64;
import java.util.Map;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

class CourseCoverIntegrationTest extends AbstractIntegrationTest {

    private static final String COURSE = "/api/learning/catalog/C-1";
    private static final String COVER = COURSE + "/cover";
    private static final String DRAFTS = "/api/learning/catalog/cover-drafts";
    private static final String UPSTREAM = "/internal/ai/covers";
    private static final byte[] PNG = bytes(new byte[] {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A}, "png-body");
    private static final byte[] JPEG = bytes(new byte[] {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0}, "jpeg-body");
    private static final byte[] WEBP = bytes("RIFF\u0010\u0000\u0000\u0000WEBPVP8 ".getBytes(StandardCharsets.ISO_8859_1), "webp-body");
    private static final String DRAFT = """
            {"title":"Leadership Basics","provider":"Provider One","description":"Lead teams through change.","category":" ",\
            "durationHours":2.5}""";
    private static final JsonMapper JSON = JsonMapper.builder().build();

    @BeforeEach
    void course() {
        jdbc.update("INSERT INTO learning.course (course_id, provider, provider_content_id, title, category, duration_hours, cost_eur, "
                + "active, external_url, version) VALUES ('C-1', 'Provider One', 'pc-1', 'Leadership Basics', 'Safety', 2.5, 0, true, "
                + "'https://courses.example.invalid/1', 0)");
    }

    static Stream<Arguments> images() {
        return Stream.of(Arguments.of(PNG, "image/png"), Arguments.of(JPEG, "image/jpeg"), Arguments.of(WEBP, "image/webp"));
    }

    @ParameterizedTest
    @MethodSource("images")
    void storesEachSupportedImageByItsRealTypeAndServesItBack(byte[] image, String type) throws Exception {
        String token = token(upload(training(), file(image, "application/octet-stream")).andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value("C-1"))
                .andExpect(jsonPath("$.version").value(0)));

        assertThat(storage.keys()).containsExactly("course-covers/" + token);
        assertThat(jdbc.queryForObject("SELECT cover_content_type FROM learning.course WHERE course_id = 'C-1'", String.class))
                .isEqualTo(type);
        mockMvc.perform(get(COVER).with(employee()))
                .andExpect(status().isOk())
                .andExpect(content().contentType(type))
                .andExpect(content().bytes(image))
                .andExpect(header().string("Cache-Control", "max-age=86400, private"))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"));
        mockMvc.perform(get(COURSE).with(manager())).andExpect(jsonPath("$.cover").value(token));
        assertThat(jdbc.queryForList("SELECT action FROM learning.audit_event", String.class)).containsExactly("catalog.cover.replace");
    }

    @Test
    void replacingTheCoverChangesTheTokenAndDeletesThePreviousObject() throws Exception {
        mockMvc.perform(get(COURSE).with(employee())).andExpect(jsonPath("$.cover").doesNotExist());
        String first = token(upload(training(), file(PNG, "image/png")).andExpect(status().isOk()));

        String second = token(upload(training(), file(JPEG, "image/jpeg")).andExpect(status().isOk()));

        assertThat(second).isNotEqualTo(first);
        assertThat(storage.keys()).containsExactly("course-covers/" + second);
        mockMvc.perform(get(COVER).with(training())).andExpect(content().contentType("image/jpeg")).andExpect(content().bytes(JPEG));
    }

    @Test
    void removesTheCoverAndItsObject() throws Exception {
        upload(training(), file(PNG, "image/png")).andExpect(status().isOk());

        mockMvc.perform(delete(COVER).with(training()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.cover").doesNotExist())
                .andExpect(jsonPath("$.version").value(0));
        mockMvc.perform(delete(COVER).with(training())).andExpect(status().isOk()).andExpect(jsonPath("$.cover").doesNotExist());

        assertThat(storage.keys()).isEmpty();
        mockMvc.perform(get(COVER).with(employee())).andExpect(status().isNotFound());
        assertThat(jdbc.queryForList("SELECT action FROM learning.audit_event ORDER BY occurred_at", String.class))
                .containsExactly("catalog.cover.replace", "catalog.cover.remove", "catalog.cover.remove");
    }

    @Test
    void rejectsFilesThatAreNotSupportedImagesWithoutStoringThem() throws Exception {
        upload(training(), file("GIF89a-not-allowed".getBytes(StandardCharsets.US_ASCII), "image/png"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.type").value("https://lighthouse.local/problems/bad-request"));
        upload(training(), file("plain text".getBytes(StandardCharsets.US_ASCII), "image/webp")).andExpect(status().isBadRequest());
        upload(training(), file(new byte[0], "image/png")).andExpect(status().isBadRequest());
        upload(training(), file(Arrays.copyOf(PNG, (int) CoverImage.MAX_BYTES + 1), "image/png"))
                .andExpect(status().isPayloadTooLarge());
        upload(training(), file(Arrays.copyOf(PNG, (int) CoverImage.MAX_BYTES), "image/png")).andExpect(status().isOk());

        assertThat(storage.keys()).hasSize(1);
    }

    @Test
    void answersNotFoundForAMissingCourseOrCover() throws Exception {
        mockMvc.perform(multipart(HttpMethod.PUT, "/api/learning/catalog/C-MISSING/cover").file(file(PNG, "image/png")).with(training()))
                .andExpect(status().isNotFound());
        mockMvc.perform(delete("/api/learning/catalog/C-MISSING/cover").with(training())).andExpect(status().isNotFound());
        mockMvc.perform(get("/api/learning/catalog/C-MISSING/cover").with(employee())).andExpect(status().isNotFound());
        mockMvc.perform(get(COVER).with(employee())).andExpect(status().isNotFound());

        assertThat(storage.keys()).isEmpty();
    }

    @Test
    void keepsTheCourseUnchangedWhenStorageFails() throws Exception {
        storage.failAll(true);

        upload(training(), file(PNG, "image/png"))
                .andExpect(status().isBadGateway())
                .andExpect(jsonPath("$.type").value("https://lighthouse.local/problems/storage-unavailable"));

        assertThat(jdbc.queryForObject("SELECT cover_key FROM learning.course WHERE course_id = 'C-1'", String.class)).isNull();
        assertThat(count("audit_event")).isZero();
    }

    @Test
    void rejectsACoverKeyWithoutItsContentType() {
        assertThat(catchThrowable(() -> jdbc.update(
                "UPDATE learning.course SET cover_key = 'course-covers/x' WHERE course_id = 'C-1'")))
                .hasMessageContaining("course_cover_check");
    }

    @Test
    void restrictsEachRouteToItsRoles() throws Exception {
        mockMvc.perform(multipart(HttpMethod.PUT, COVER).file(file(PNG, "image/png"))).andExpect(status().isUnauthorized());
        mockMvc.perform(delete(COVER)).andExpect(status().isUnauthorized());
        mockMvc.perform(get(COVER)).andExpect(status().isUnauthorized());
        mockMvc.perform(post(DRAFTS).contentType(MediaType.APPLICATION_JSON).content(DRAFT)).andExpect(status().isUnauthorized());

        upload(employee(), file(PNG, "image/png")).andExpect(status().isForbidden());
        upload(manager(), file(PNG, "image/png")).andExpect(status().isForbidden());
        mockMvc.perform(delete(COVER).with(manager())).andExpect(status().isForbidden());
        mockMvc.perform(get(COVER).with(asUser("finance@example.invalid", "ROLE_FINANCE"))).andExpect(status().isForbidden());
        draft(employee(), DRAFT).andExpect(status().isForbidden());
        draft(asUser("operator", "ROLE_ADMIN"), DRAFT).andExpect(status().isForbidden());

        assertThat(storage.keys()).isEmpty();
        assertThat(STUBS.received(UPSTREAM)).isEmpty();
    }

    @Test
    void draftsACoverThroughIntegrationsAndAnswersTheImageByItsRealType() throws Exception {
        STUBS.reply(UPSTREAM, 200, answer("image/png", Base64.getEncoder().encodeToString(WEBP)), Map.of());

        draft(training(), DRAFT)
                .andExpect(status().isOk())
                .andExpect(content().contentType("image/webp"))
                .andExpect(content().bytes(WEBP))
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"));

        StubServices.Received forwarded = STUBS.received(UPSTREAM).get(0);
        assertThat(forwarded.header("Authorization")).isEqualTo("Bearer service-token");
        assertThat(forwarded.header("X-User-Authorization")).isEqualTo("Bearer token");
        assertThat(forwarded.header("X-Correlation-Id")).isEqualTo("corr-cover-1");
        assertThat(JSON.readTree(forwarded.body())).isEqualTo(JSON.readTree("""
                {"course":{"title":"Leadership Basics","provider":"Provider One","description":"Lead teams through change.",\
                "durationHours":2.5}}"""));
        assertThat(storage.keys()).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(ints = {400, 403, 429, 500, 503})
    void mapsTheIntegrationsAnswerForADraft(int upstream) throws Exception {
        STUBS.reply(UPSTREAM, upstream, "{}", Map.of("Retry-After", "9"));

        ResultActions result = draft(training(), DRAFT).andExpect(status().is(upstream >= 500 ? 503 : upstream));

        if (upstream == 429) {
            result.andExpect(header().string("Retry-After", "9"));
        }
        if (upstream >= 500) {
            result.andExpect(jsonPath("$.type").value("https://lighthouse.local/problems/insight-unavailable"));
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"{\"contentType\":\"image/png\"}", "{\"contentType\":\"image/png\",\"image\":\"not base64!\"}",
            "{\"contentType\":\"image/png\",\"image\":\"cGxhaW4gdGV4dA==\"}", "{\"contentType\":\"image/png\",\"image\":7}"})
    void answersUnavailableWhenIntegrationsReturnsNoUsableImage(String body) throws Exception {
        STUBS.reply(UPSTREAM, 200, body, Map.of());

        draft(training(), DRAFT)
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.type").value("https://lighthouse.local/problems/insight-unavailable"));
    }

    @Test
    void rejectsAnIncompleteDraftWithoutCallingIntegrations() throws Exception {
        draft(training(), DRAFT.replace("Lead teams through change.", " ")).andExpect(status().isBadRequest());
        draft(training(), DRAFT.replace("Leadership Basics", "t".repeat(301))).andExpect(status().isBadRequest());
        draft(training(), DRAFT.replace("Provider One", "p".repeat(101))).andExpect(status().isBadRequest());
        draft(training(), DRAFT.replace("2.5", "-1")).andExpect(status().isBadRequest());

        assertThat(STUBS.received(UPSTREAM)).isEmpty();
    }

    private ResultActions upload(RequestPostProcessor user, MockMultipartFile file) throws Exception {
        return mockMvc.perform(multipart(HttpMethod.PUT, COVER).file(file).with(user));
    }

    private ResultActions draft(RequestPostProcessor user, String body) throws Exception {
        return mockMvc.perform(post(DRAFTS).with(user).header("X-Correlation-Id", "corr-cover-1")
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private static String token(ResultActions result) throws Exception {
        JsonNode course = JSON.readTree(result.andReturn().getResponse().getContentAsString());
        String token = course.get("cover").stringValue();
        assertThat(token).isNotBlank();
        return token;
    }

    private static String answer(String contentType, String image) {
        return "{\"contentType\":\"" + contentType + "\",\"image\":\"" + image + "\"}";
    }

    private static MockMultipartFile file(byte[] content, String declaredType) {
        return new MockMultipartFile("file", "cover.bin", declaredType, content);
    }

    private static byte[] bytes(byte[] signature, String body) {
        byte[] tail = body.getBytes(StandardCharsets.US_ASCII);
        byte[] result = Arrays.copyOf(signature, signature.length + tail.length);
        System.arraycopy(tail, 0, result, signature.length, tail.length);
        return result;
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
