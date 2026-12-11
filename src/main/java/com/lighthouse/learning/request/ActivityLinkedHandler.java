package com.lighthouse.learning.request;

import com.lighthouse.learning.platform.logging.OperationLog;
import com.lighthouse.learning.platform.messaging.EventEnvelope;
import com.lighthouse.learning.platform.messaging.EventHandler;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

@Component
@RequiredArgsConstructor
@Slf4j
class ActivityLinkedHandler implements EventHandler {

    private final TrainingRequestRepository requests;
    private final RequestWorkflow workflow;
    private final JsonMapper mapper;

    @Override
    public String eventType() {
        return "compliance.request.activity-linked";
    }

    @Override
    public void handle(EventEnvelope envelope) {
        OperationLog operation = OperationLog.start(log, "request.implement");
        ActivityLinkedPayload payload = mapper.treeToValue(envelope.payload(), ActivityLinkedPayload.class);
        boolean implemented = requests.findById(payload.requestId())
                .filter(request -> request.getState() == RequestState.APPROVED && payload.showsProgress())
                .map(this::implement)
                .orElse(false);
        operation.write(implemented ? "success" : "rejected", Map.of("requestId", String.valueOf(payload.requestId())));
    }

    private boolean implement(TrainingRequest request) {
        workflow.implement(request, true);
        return true;
    }
}
