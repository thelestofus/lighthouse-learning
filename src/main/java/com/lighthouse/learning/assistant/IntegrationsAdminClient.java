package com.lighthouse.learning.assistant;

import com.lighthouse.learning.platform.logging.OperationLog;
import com.lighthouse.learning.platform.web.ApiException;
import com.lighthouse.learning.platform.web.CorrelationId;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

@Component
@RequiredArgsConstructor
@Slf4j
public class IntegrationsAdminClient {

    private final RestClient integrationsAdminRestClient;
    private final ServiceTokenClient serviceTokens;

    public List<PromptSection> promptSections() {
        return fetch("/internal/ai/prompt-sections", PromptSection[].class, "assistant.prompt-sections",
                "The prompt sections are not available right now.");
    }

    public List<AiRoute> routes() {
        return fetch("/internal/ai/routes", AiRoute[].class, "assistant.routes", "The model routes are not available right now.");
    }

    private <T> List<T> fetch(String path, Class<T[]> type, String operationName, String unavailable) {
        OperationLog operation = OperationLog.start(log, operationName);
        try {
            T[] items = integrationsAdminRestClient.get()
                    .uri(path)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + serviceTokens.bearer())
                    .header(CorrelationId.HEADER, CorrelationId.current())
                    .retrieve()
                    .body(type);
            if (items == null) {
                throw new IllegalStateException("Integrations returned an empty body");
            }
            operation.success(Map.of("dependency", "integrations", "items", items.length));
            return Arrays.asList(items);
        } catch (RestClientException | IllegalStateException exception) {
            operation.write("failed", Map.of("dependency", "integrations", "errorClass", exception.getClass().getName()));
            throw ApiException.serviceUnavailable("assistant-unavailable", unavailable);
        }
    }
}
