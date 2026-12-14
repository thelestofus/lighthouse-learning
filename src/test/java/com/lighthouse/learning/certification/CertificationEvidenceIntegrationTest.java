package com.lighthouse.learning.certification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

class CertificationEvidenceIntegrationTest extends AbstractCertificationIntegrationTest {

    @Test
    void registersWithAReferenceAndStoresNothing() throws Exception {
        String id = registerWithReference();

        assertThat(column(id, "state")).isEqualTo("PENDING_VALIDATION");
        assertThat(column(id, "evidence_object_key")).isNull();
        assertThat(storage.keys()).isEmpty();
    }

    @Test
    void rejectsARegistrationWithoutAnyEvidence() throws Exception {
        mockMvc.perform(post("/api/learning/certifications")
                .with(employee()).contentType("application/json")
                .content("""
                        {"name":"Synthetic Certificate","issuer":"Example Institute","obtainedDate":"2026-01-10",\
                        "expirationDate":"2027-12-31","roleRelevant":true}"""))
                .andExpect(status().isBadRequest());

        assertThat(count("certification")).isZero();
    }

    @Test
    void storesTheFileUnderAnOpaqueKeyWithTheSniffedTypeAndChecksum() throws Exception {
        String id = registerWithFileAndGetId();

        String objectKey = column(id, "evidence_object_key");
        assertThat(objectKey).matches("certifications/[0-9a-f-]{36}");
        assertThat(storage.keys()).containsExactly(objectKey);
        assertThat(column(id, "evidence_content_type")).isEqualTo("application/pdf");
        assertThat(column(id, "evidence_sha256")).isEqualTo(EvidenceDigest.sha256(PDF_BYTES));
        assertThat(column(id, "evidence_file_name")).doesNotContain("(", ")", " ");
    }

    @Test
    void streamsTheExactBytesToTheOwnerTheDirectManagerAndTraining() throws Exception {
        String id = registerWithFileAndGetId();

        for (RequestPostProcessor viewer : new RequestPostProcessor[] {employee(), manager(), training()}) {
            MvcResult result = mockMvc.perform(get("/api/learning/certifications/" + id + "/evidence").with(viewer))
                    .andExpect(status().isOk())
                    .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                    .andReturn();
            assertThat(result.getResponse().getContentAsByteArray()).isEqualTo(PDF_BYTES);
            assertThat(result.getResponse().getContentType()).isEqualTo("application/pdf");
            assertThat(result.getResponse().getHeader(HttpHeaders.CONTENT_DISPOSITION)).startsWith("attachment");
        }
    }

    @Test
    void answersNotFoundToAnyoneOutOfScope() throws Exception {
        String id = registerWithFileAndGetId();

        mockMvc.perform(get("/api/learning/certifications/" + id + "/evidence").with(otherManager()))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/learning/certifications/" + id + "/evidence")
                .with(asUser("other.employee@example.invalid", "ROLE_EMPLOYEE")))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/learning/certifications/" + id).with(otherManager())).andExpect(status().isNotFound());
    }

    @Test
    void requiresAnAuthenticatedUser() throws Exception {
        mockMvc.perform(get("/api/learning/certifications/mine")).andExpect(status().isUnauthorized());
    }

    @Test
    void failsWithBadGatewayAndWritesNothingWhenTheUploadFails() throws Exception {
        storage.failAll(true);

        registerWithFile(employee(), PDF_BYTES).andExpect(status().isBadGateway())
                .andExpect(jsonPath("$.type").value("https://lighthouse.local/problems/storage-unavailable"));

        assertThat(count("certification")).isZero();
        assertThat(storage.keys()).isEmpty();
    }

    @Test
    void distinguishesMissingStoredFilesFromUnavailableStorage() throws Exception {
        String id = registerWithFileAndGetId();
        storage.delete(column(id, "evidence_object_key"));

        mockMvc.perform(get("/api/learning/certifications/" + id + "/document-reading?language=en").with(training()))
                .andExpect(status().isBadGateway())
                .andExpect(jsonPath("$.type").value("https://lighthouse.local/problems/evidence-missing"));

        storage.failAll(true);
        mockMvc.perform(get("/api/learning/certifications/" + id + "/evidence").with(training()))
                .andExpect(status().isBadGateway())
                .andExpect(jsonPath("$.type").value("https://lighthouse.local/problems/storage-unavailable"));
    }

    @Test
    void refusesToServeEvidenceWhoseChecksumNoLongerMatches() throws Exception {
        String id = registerWithFileAndGetId();
        storage.tamper(column(id, "evidence_object_key"), "tampered".getBytes());

        mockMvc.perform(get("/api/learning/certifications/" + id + "/evidence").with(employee()))
                .andExpect(status().isBadGateway())
                .andExpect(jsonPath("$.type").value("https://lighthouse.local/problems/evidence-corrupted"));
    }

    @Test
    void limitsUploadsToFivePerTenMinutes() throws Exception {
        for (int index = 0; index < EvidenceUploadLimit.MAX_UPLOADS; index++) {
            registerWithFile(employee(), PDF_BYTES).andExpect(status().isCreated());
        }

        registerWithFile(employee(), PDF_BYTES).andExpect(status().isTooManyRequests());

        assertThat(count("certification")).isEqualTo(EvidenceUploadLimit.MAX_UPLOADS);
        assertThat(storage.keys()).hasSize(EvidenceUploadLimit.MAX_UPLOADS);
    }
}
