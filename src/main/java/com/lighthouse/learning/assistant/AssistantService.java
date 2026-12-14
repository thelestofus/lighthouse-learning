package com.lighthouse.learning.assistant;

import com.lighthouse.learning.admin.AiPolicies;
import com.lighthouse.learning.admin.AiPolicy;
import com.lighthouse.learning.admin.AiPrompts;
import com.lighthouse.learning.platform.http.RetryAfter;
import com.lighthouse.learning.platform.logging.OperationLog;
import com.lighthouse.learning.platform.security.LighthouseRole;
import com.lighthouse.learning.platform.web.ApiException;
import com.lighthouse.learning.platform.web.CorrelationId;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.client.ClientHttpResponse;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.stereotype.Service;
import org.springframework.web.client.HttpStatusCodeException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseBodyEmitter;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

@Service
@RequiredArgsConstructor
@Slf4j
public class AssistantService {

    private static final String INVESTIGATIONS_PATH = "/internal/ai/investigations";
    private static final String STREAM_PATH = INVESTIGATIONS_PATH + "/stream";
    private static final String USER_AUTHORIZATION = "X-User-Authorization";
    private static final long DEFAULT_RETRY_AFTER_SECONDS = 60;
    private static final long STREAM_TIMEOUT_MS = 270_000;

    private final AiPolicies policies;
    private final AiPrompts prompts;
    private final RestClient integrationsRestClient;
    private final RestClient integrationsAdminRestClient;
    private final ServiceTokenClient serviceTokens;
    private final ConversationStore conversations;
    private final JsonMapper mapper;
    private final AssistantStreamRunner streams;
    private final AssistantUsageRecorder usages;

    public JsonNode ask(String userToken, ConversationOwner owner, AssistantQuestionCommand command) {
        Prepared prepared = prepare(owner, command);
        OperationLog operation = OperationLog.start(log, "assistant.ask");
        UsageTracker usage = prepared.usage();
        try {
            ObjectNode answer = investigate(userToken, prepared.request());
            String mode = answer.path("mode").asString("unknown");
            JsonNode remembered = remember(owner, command, answer, usage);
            operation.success(Map.of("dependency", "integrations", "mode", mode));
            return remembered;
        } catch (HttpStatusCodeException exception) {
            throw rejected(operation, exception, usage);
        } catch (RestClientException | IllegalStateException exception) {
            operation.write("failed", Map.of("dependency", "integrations", "errorClass", exception.getClass().getName()));
            throw unavailable();
        } finally {
            usage.finish(UsageOutcome.FAILED);
        }
    }

    public void cancel(String userToken, UUID requestId) {
        OperationLog operation = OperationLog.start(log, "assistant.cancel");
        try {
            integrationsAdminRestClient.post()
                    .uri(INVESTIGATIONS_PATH + "/{id}/cancel", requestId)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + serviceTokens.bearer())
                    .header(USER_AUTHORIZATION, "Bearer " + userToken)
                    .header(CorrelationId.HEADER, CorrelationId.current())
                    .retrieve()
                    .toBodilessEntity();
            operation.success(Map.of("dependency", "integrations"));
        } catch (RestClientException | IllegalStateException exception) {
            operation.write("failed", Map.of("dependency", "integrations", "errorClass", exception.getClass().getName()));
            throw unavailable();
        }
    }

    public ResponseBodyEmitter askStreaming(String userToken, ConversationOwner owner, AssistantQuestionCommand command) {
        Prepared prepared = prepare(owner, command);
        OperationLog operation = OperationLog.start(log, "assistant.ask");
        UsageTracker usage = prepared.usage();
        ClientHttpResponse response = openStream(userToken, prepared.request(), operation, usage);
        ResponseBodyEmitter emitter = new ResponseBodyEmitter(STREAM_TIMEOUT_MS);
        streams.run(() -> relay(response, emitter, owner, command, operation, usage));
        return emitter;
    }

    private record Prepared(InvestigationRequest request, UsageTracker usage) {
    }

    private Prepared prepare(ConversationOwner owner, AssistantQuestionCommand command) {
        requireScenarioRole(owner, command);
        List<HistoryTurn> history = conversations.history(owner, command.conversationId());
        AiPolicies.Revision policy = policies.forInvestigation();
        AiPrompts.Revision prompt = prompts.latest();
        AiPolicy resolved = policy.policy().withSections(prompt.resolve(policy.policy().sections()));
        UsageTracker usage = usages.start(owner, command, resolved.model(), prompt.revision(), policy.revision());
        return new Prepared(new InvestigationRequest(command.question(), history, resolved, command.scenarioId(),
                Boolean.TRUE.equals(command.spoken())), usage);
    }

    private static void requireScenarioRole(ConversationOwner owner, AssistantQuestionCommand command) {
        if (command.scenarioId() != null && !LighthouseRole.TRAINING.claimValue().equals(owner.role())) {
            throw ApiException.forbidden("Scenarios are available to training only.");
        }
    }

    private ClientHttpResponse openStream(String userToken, InvestigationRequest request, OperationLog operation, UsageTracker usage) {
        try {
            ClientHttpResponse response = integrationsRestClient.post()
                    .uri(STREAM_PATH)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + serviceTokens.bearer())
                    .header(USER_AUTHORIZATION, "Bearer " + userToken)
                    .header(CorrelationId.HEADER, CorrelationId.current())
                    .body(request)
                    .exchange((clientRequest, clientResponse) -> clientResponse, false);
            if (response.getStatusCode().isError()) {
                try (response) {
                    throw rejected(operation, failureOf(response), usage);
                }
            }
            return response;
        } catch (IOException | RestClientException | IllegalStateException exception) {
            operation.write("failed", Map.of("dependency", "integrations", "errorClass", exception.getClass().getName()));
            usage.finish(UsageOutcome.FAILED);
            throw unavailable();
        }
    }

    private void relay(ClientHttpResponse response, ResponseBodyEmitter emitter, ConversationOwner owner, AssistantQuestionCommand command,
            OperationLog operation, UsageTracker usage) {
        AssistantStream stream = new AssistantStream(mapper, line -> emitter.send(line, MediaType.APPLICATION_NDJSON));
        AssistantStream.End end = AssistantStream.End.INCOMPLETE;
        try (response) {
            end = stream.relay(response.getBody(), answer -> remember(owner, command, answer, usage));
            if (end == AssistantStream.End.ANSWERED) {
                operation.success(Map.of("dependency", "integrations", "mode", "stream"));
            } else if (end == AssistantStream.End.CANCELLED) {
                operation.write("cancelled", Map.of("dependency", "integrations"));
            } else if (end == AssistantStream.End.FAILED) {
                operation.write("failed", Map.of("dependency", "integrations", "errorClass", "UpstreamError"));
            } else {
                operation.write("failed", Map.of("dependency", "integrations", "errorClass", "IncompleteStream"));
                stream.error(HttpStatus.SERVICE_UNAVAILABLE.value());
            }
        } catch (RuntimeException | IOException exception) {
            operation.write("failed", Map.of("dependency", "integrations", "errorClass", exception.getClass().getName()));
            sendError(stream);
        } finally {
            if (end != AssistantStream.End.CANCELLED) {
                usage.finish(UsageOutcome.FAILED);
            }
            emitter.complete();
        }
    }

    private static void sendError(AssistantStream stream) {
        try {
            stream.error(HttpStatus.SERVICE_UNAVAILABLE.value());
        } catch (IOException | IllegalStateException closed) {
            log.atDebug().addKeyValue("operation", "assistant.ask").log("assistant.stream.closed");
        }
    }

    private static HttpStatusCodeException failureOf(ClientHttpResponse response) throws IOException {
        byte[] body = response.getBody().readAllBytes();
        return HttpClientErrorException.create(response.getStatusCode(), "", response.getHeaders(), body, StandardCharsets.UTF_8);
    }

    private JsonNode remember(ConversationOwner owner, AssistantQuestionCommand command, ObjectNode answer, UsageTracker usage) {
        usage.received(answer);
        answer.remove(List.of("toolCalls", "usage", "route"));
        ConversationStore.RecordedTurn turn = conversations.record(owner, command.conversationId(), command.question(),
                mapper.writeValueAsString(answer));
        usage.stored(turn);
        usage.answered();
        answer.put("conversationId", turn.conversationId().toString());
        answer.put("turnId", turn.turnId().toString());
        return answer;
    }

    private ObjectNode investigate(String userToken, InvestigationRequest request) {
        JsonNode answer = integrationsRestClient.post()
                .uri(INVESTIGATIONS_PATH)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + serviceTokens.bearer())
                .header(USER_AUTHORIZATION, "Bearer " + userToken)
                .header(CorrelationId.HEADER, CorrelationId.current())
                .body(request)
                .retrieve()
                .body(JsonNode.class);
        if (answer instanceof ObjectNode object) {
            return object;
        }
        throw new IllegalStateException("Integrations returned an unexpected answer");
    }

    private static ApiException rejected(OperationLog operation, HttpStatusCodeException exception, UsageTracker usage) {
        HttpStatus status = HttpStatus.resolve(exception.getStatusCode().value());
        if (status == HttpStatus.TOO_MANY_REQUESTS) {
            long retryAfter = RetryAfter.seconds(exception, DEFAULT_RETRY_AFTER_SECONDS);
            operation.write("rate_limited", Map.of("dependency", "integrations", "retryAfterSeconds", retryAfter));
            usage.finish(UsageOutcome.RATE_LIMITED);
            return ApiException.tooManyRequests("The assistant is busy. Try again later.", retryAfter);
        }
        operation.write("failed", Map.of("dependency", "integrations", "status", exception.getStatusCode().value()));
        if (status == HttpStatus.BAD_REQUEST) {
            usage.finish(UsageOutcome.REFUSED);
            return ApiException.badRequest("The question is invalid.");
        }
        usage.finish(UsageOutcome.FAILED);
        return unavailable();
    }

    private static ApiException unavailable() {
        return ApiException.serviceUnavailable("assistant-unavailable", "The assistant is not available right now.");
    }
}
