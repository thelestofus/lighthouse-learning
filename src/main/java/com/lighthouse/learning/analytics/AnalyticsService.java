package com.lighthouse.learning.analytics;

import com.lighthouse.learning.assistant.ServiceTokenClient;
import com.lighthouse.learning.platform.logging.OperationLog;
import com.lighthouse.learning.platform.web.ApiException;
import com.lighthouse.learning.platform.web.CorrelationId;
import java.net.URI;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.client.HttpStatusCodeException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.util.UriBuilder;
import tools.jackson.databind.JsonNode;

@Service
@RequiredArgsConstructor
@Slf4j
public class AnalyticsService {

    private static final String REPORTS_PATH = "/internal/analytics/reports";
    private static final String REPORT_PATH = "/internal/analytics/reports/{id}";
    private static final String USER_AUTHORIZATION = "X-User-Authorization";
    private static final String UNAVAILABLE_TYPE = "analytics-unavailable";
    private static final String UNAVAILABLE = "Analytics are not available right now.";

    private final RestClient analyticsRestClient;
    private final ServiceTokenClient serviceTokens;

    public JsonNode reports(String userToken) {
        OperationLog operation = OperationLog.start(log, "analytics.reports");
        return exchange(operation, Map.of("dependency", "integrations"), userToken, uri -> uri.path(REPORTS_PATH).build());
    }

    public JsonNode report(String userToken, String id, String from, String to) {
        OperationLog operation = OperationLog.start(log, "analytics.report");
        return exchange(operation, Map.of("dependency", "integrations", "report", id), userToken, uri -> uri.path(REPORT_PATH)
                .queryParamIfPresent("from", Optional.ofNullable(from))
                .queryParamIfPresent("to", Optional.ofNullable(to))
                .build(id));
    }

    private JsonNode exchange(OperationLog operation, Map<String, Object> details, String userToken, Function<UriBuilder, URI> uri) {
        try {
            JsonNode result = present(analyticsRestClient.get().uri(uri)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + serviceTokens.bearer())
                    .header(USER_AUTHORIZATION, "Bearer " + userToken)
                    .header(CorrelationId.HEADER, CorrelationId.current())
                    .retrieve()
                    .body(JsonNode.class));
            operation.success(details);
            return result;
        } catch (HttpStatusCodeException exception) {
            throw rejected(operation, details, exception);
        } catch (RestClientException | IllegalStateException exception) {
            operation.write("failed", with(details, "errorClass", exception.getClass().getName()));
            throw ApiException.serviceUnavailable(UNAVAILABLE_TYPE, UNAVAILABLE);
        }
    }

    private static JsonNode present(JsonNode result) {
        if (result == null || !result.isObject()) {
            throw new IllegalStateException("Integrations returned an unexpected report");
        }
        return result;
    }

    private static ApiException rejected(OperationLog operation, Map<String, Object> details, HttpStatusCodeException exception) {
        operation.write("failed", with(details, "status", exception.getStatusCode().value()));
        HttpStatus status = HttpStatus.resolve(exception.getStatusCode().value());
        if (status == HttpStatus.BAD_REQUEST) {
            return ApiException.badRequest("The report period is invalid.");
        }
        if (status == HttpStatus.FORBIDDEN) {
            return ApiException.forbidden("Analytics are not available to your role.");
        }
        if (status == HttpStatus.NOT_FOUND) {
            return ApiException.notFound("This report does not exist.");
        }
        return ApiException.serviceUnavailable(UNAVAILABLE_TYPE, UNAVAILABLE);
    }

    private static Map<String, Object> with(Map<String, Object> details, String key, Object value) {
        Map<String, Object> fields = new LinkedHashMap<>(details);
        fields.put(key, value);
        return fields;
    }
}
