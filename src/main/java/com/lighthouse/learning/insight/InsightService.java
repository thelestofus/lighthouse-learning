package com.lighthouse.learning.insight;

import com.lighthouse.learning.assistant.ServiceTokenClient;
import com.lighthouse.learning.certification.EvidenceReader;
import com.lighthouse.learning.people.Person;
import com.lighthouse.learning.platform.http.RetryAfter;
import com.lighthouse.learning.platform.logging.OperationLog;
import com.lighthouse.learning.platform.security.LighthouseRole;
import com.lighthouse.learning.platform.web.ApiException;
import com.lighthouse.learning.platform.web.CorrelationId;
import java.util.Map;
import java.util.function.Supplier;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.client.MultipartBodyBuilder;
import org.springframework.stereotype.Service;
import org.springframework.web.client.HttpStatusCodeException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.multipart.MultipartFile;
import tools.jackson.databind.JsonNode;

@Service
@RequiredArgsConstructor
@Slf4j
public class InsightService {

    private static final String INSIGHT_PATH = "/internal/ai/insights/{kind}";
    private static final String CERTIFICATE_PATH = "/internal/ai/insights/certificate-reading";
    private static final String COVER_PATH = "/internal/ai/covers";
    private static final String USER_AUTHORIZATION = "X-User-Authorization";
    private static final int MAX_FACTS_CHARACTERS = 96 * 1024;
    private static final long DEFAULT_RETRY_AFTER_SECONDS = 60;
    private static final String UNAVAILABLE = "AI is not available right now.";

    private final RestClient insightRestClient;
    private final RestClient coverRestClient;
    private final ServiceTokenClient serviceTokens;
    private final EvidenceReader evidence;

    public JsonNode generate(String userToken, String kind, JsonNode body) {
        String json = body.toString();
        if (json.length() > MAX_FACTS_CHARACTERS) {
            throw ApiException.payloadTooLarge("The facts for this insight are too large.");
        }
        OperationLog operation = OperationLog.start(log, "insight.generate");
        return exchange(operation, kind, Map.of("dependency", "integrations", "kind", kind, "inputCharacters", json.length()),
                () -> authorized(insightRestClient.post().uri(INSIGHT_PATH, kind), userToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .body(json)
                        .retrieve()
                        .body(JsonNode.class));
    }

    public JsonNode draftCover(String userToken, Map<String, Object> request) {
        OperationLog operation = OperationLog.start(log, "insight.cover");
        String kind = "cover";
        return exchange(operation, kind, Map.of("dependency", "integrations", "kind", kind),
                () -> authorized(coverRestClient.post().uri(COVER_PATH), userToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .body(request)
                        .retrieve()
                        .body(JsonNode.class));
    }

    public JsonNode readCertificate(String userToken, String language, MultipartFile file) {
        return read(userToken, language, InsightDocument.of(file));
    }

    public JsonNode readCertification(String userToken, LighthouseRole role, Person viewer, String certificationId, String language) {
        return read(userToken, language, InsightDocument.of(evidence.read(role, viewer, certificationId).bytes()));
    }

    private JsonNode read(String userToken, String language, InsightDocument document) {
        OperationLog operation = OperationLog.start(log, "insight.certificate");
        String kind = "certificate-reading";
        return exchange(operation, kind, Map.of("dependency", "integrations", "kind", kind, "sizeBytes", document.content().length),
                () -> authorized(insightRestClient.post().uri(CERTIFICATE_PATH), userToken)
                        .contentType(MediaType.MULTIPART_FORM_DATA)
                        .body(multipart(language, document))
                        .retrieve()
                        .body(JsonNode.class));
    }

    private static JsonNode exchange(OperationLog operation, String kind, Map<String, Object> details, Supplier<JsonNode> call) {
        try {
            JsonNode result = present(call.get());
            operation.success(details);
            return result;
        } catch (HttpStatusCodeException exception) {
            throw rejected(operation, exception, kind);
        } catch (RestClientException | IllegalStateException exception) {
            throw failed(operation, exception, kind);
        }
    }

    private RestClient.RequestBodySpec authorized(RestClient.RequestBodySpec request, String userToken) {
        return request.header(HttpHeaders.AUTHORIZATION, "Bearer " + serviceTokens.bearer())
                .header(USER_AUTHORIZATION, "Bearer " + userToken)
                .header(CorrelationId.HEADER, CorrelationId.current());
    }

    private static Object multipart(String language, InsightDocument document) {
        MultipartBodyBuilder parts = new MultipartBodyBuilder();
        parts.part("file", document.content()).filename(document.fileName()).contentType(MediaType.parseMediaType(document.contentType()));
        parts.part("language", language);
        return parts.build();
    }

    private static JsonNode present(JsonNode result) {
        if (result == null || !result.isObject()) {
            throw new IllegalStateException("Integrations returned an unexpected insight");
        }
        return result;
    }

    private static ApiException rejected(OperationLog operation, HttpStatusCodeException exception, String kind) {
        HttpStatus status = HttpStatus.resolve(exception.getStatusCode().value());
        if (status == HttpStatus.TOO_MANY_REQUESTS) {
            long retryAfter = RetryAfter.seconds(exception, DEFAULT_RETRY_AFTER_SECONDS);
            operation.write("rate_limited", Map.of("dependency", "integrations", "kind", kind, "retryAfterSeconds", retryAfter));
            return ApiException.tooManyRequests("AI is busy. Try again later.", retryAfter);
        }
        operation.write("failed", Map.of("dependency", "integrations", "kind", kind, "status", exception.getStatusCode().value()));
        if (status == HttpStatus.BAD_REQUEST || status == HttpStatus.PAYLOAD_TOO_LARGE) {
            return ApiException.badRequest("The facts do not match this insight.");
        }
        if (status == HttpStatus.FORBIDDEN) {
            return ApiException.forbidden("This insight is not available to your role.");
        }
        if (status == HttpStatus.NOT_FOUND) {
            return ApiException.notFound("This insight does not exist.");
        }
        return ApiException.serviceUnavailable("insight-unavailable", UNAVAILABLE);
    }

    private static ApiException failed(OperationLog operation, RuntimeException exception, String kind) {
        operation.write("failed", Map.of("dependency", "integrations", "kind", kind, "errorClass", exception.getClass().getName()));
        return ApiException.serviceUnavailable("insight-unavailable", UNAVAILABLE);
    }
}
