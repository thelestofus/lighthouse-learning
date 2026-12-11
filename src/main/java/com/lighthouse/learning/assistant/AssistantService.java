package com.lighthouse.learning.assistant;

import com.lighthouse.learning.platform.logging.OperationLog;
import com.lighthouse.learning.platform.web.ApiException;
import com.lighthouse.learning.platform.web.CorrelationId;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.client.HttpStatusCodeException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import tools.jackson.databind.JsonNode;

@Service
@RequiredArgsConstructor
@Slf4j
public class AssistantService {

    private static final String INVESTIGATIONS_PATH = "/internal/ai/investigations";
    private static final String USER_AUTHORIZATION = "X-User-Authorization";
    private static final long DEFAULT_RETRY_AFTER_SECONDS = 60;

    private final RestClient integrationsRestClient;
    private final ServiceTokenClient serviceTokens;

    public JsonNode ask(String userToken, AssistantQuestionCommand command) {
        OperationLog operation = OperationLog.start(log, "assistant.ask");
        try {
            JsonNode answer = investigate(userToken, command);
            operation.success(Map.of("dependency", "integrations", "mode", answer.path("mode").asString("unknown")));
            return answer;
        } catch (HttpStatusCodeException exception) {
            throw rejected(operation, exception);
        } catch (RestClientException | IllegalStateException exception) {
            operation.write("failed", Map.of("dependency", "integrations", "errorClass", exception.getClass().getName()));
            throw unavailable();
        }
    }

    private JsonNode investigate(String userToken, AssistantQuestionCommand command) {
        JsonNode answer = integrationsRestClient.post()
                .uri(INVESTIGATIONS_PATH)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + serviceTokens.bearer())
                .header(USER_AUTHORIZATION, "Bearer " + userToken)
                .header(CorrelationId.HEADER, CorrelationId.current())
                .body(command)
                .retrieve()
                .body(JsonNode.class);
        if (answer == null) {
            throw new IllegalStateException("Integrations returned an empty answer");
        }
        return answer;
    }

    private static ApiException rejected(OperationLog operation, HttpStatusCodeException exception) {
        HttpStatus status = HttpStatus.resolve(exception.getStatusCode().value());
        if (status == HttpStatus.TOO_MANY_REQUESTS) {
            long retryAfter = retryAfterSeconds(exception);
            operation.write("rate_limited", Map.of("dependency", "integrations", "retryAfterSeconds", retryAfter));
            return ApiException.tooManyRequests("The assistant is busy. Try again later.", retryAfter);
        }
        operation.write("failed", Map.of("dependency", "integrations", "status", exception.getStatusCode().value()));
        if (status == HttpStatus.BAD_REQUEST) {
            return ApiException.badRequest("The question is invalid.");
        }
        return unavailable();
    }

    private static long retryAfterSeconds(HttpStatusCodeException exception) {
        String header = exception.getResponseHeaders() == null ? null : exception.getResponseHeaders().getFirst(HttpHeaders.RETRY_AFTER);
        try {
            return Long.parseLong(header);
        } catch (NumberFormatException malformed) {
            return DEFAULT_RETRY_AFTER_SECONDS;
        }
    }

    private static ApiException unavailable() {
        return ApiException.serviceUnavailable("assistant-unavailable", "The assistant is not available right now.");
    }
}
