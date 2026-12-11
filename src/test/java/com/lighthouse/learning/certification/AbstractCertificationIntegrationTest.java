package com.lighthouse.learning.certification;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.lighthouse.learning.request.AbstractRequestIntegrationTest;
import java.nio.charset.StandardCharsets;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockMultipartHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

abstract class AbstractCertificationIntegrationTest extends AbstractRequestIntegrationTest {

    protected static final byte[] PDF_BYTES = "%PDF-1.7 synthetic evidence".getBytes(StandardCharsets.US_ASCII);

    protected String registerWithReference() throws Exception {
        String response = mockMvc.perform(post("/api/learning/certifications").with(employee())
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"name":"Synthetic Certificate","issuer":"Example Institute","obtainedDate":"2026-01-10",\
                        "expirationDate":"2027-12-31","roleRelevant":true,"evidenceReference":"evidence://synthetic/1"}"""))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(response, "$.id");
    }

    protected ResultActions registerWithFile(RequestPostProcessor user, byte[] content) throws Exception {
        MockMultipartHttpServletRequestBuilder request = multipart("/api/learning/certifications")
                .file(new MockMultipartFile("evidence", "My Cert (final).html", "text/html", content))
                .param("name", "Synthetic Certificate")
                .param("issuer", "Example Institute")
                .param("obtainedDate", "2026-01-10")
                .param("expirationDate", "2027-12-31")
                .param("roleRelevant", "true");
        return mockMvc.perform(request.with(user));
    }

    protected String registerWithFileAndGetId() throws Exception {
        String response = registerWithFile(employee(), PDF_BYTES).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(response, "$.id");
    }

    protected ResultActions decide(String certificationId, String decision, long version, String idempotencyKey) throws Exception {
        return mockMvc.perform(post("/api/learning/certifications/" + certificationId + "/decisions").with(training())
                .header("Idempotency-Key", idempotencyKey)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"decision\":\"%s\",\"comment\":\"checked\",\"expectedVersion\":%d}".formatted(decision, version)));
    }

    protected String column(String certificationId, String column) {
        return jdbc.queryForObject("SELECT " + column + "::text FROM learning.certification WHERE certification_id = ?",
                String.class, certificationId);
    }
}
