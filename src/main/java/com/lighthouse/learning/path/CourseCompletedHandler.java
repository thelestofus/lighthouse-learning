package com.lighthouse.learning.path;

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
class CourseCompletedHandler implements EventHandler {

    private final ModuleCompletionRepository completions;
    private final JsonMapper mapper;

    @Override
    public String eventType() {
        return "compliance.course.completed";
    }

    @Override
    public void handle(EventEnvelope envelope) {
        OperationLog operation = OperationLog.start(log, "path.completion.record");
        CourseCompletedPayload payload = mapper.treeToValue(envelope.payload(), CourseCompletedPayload.class);
        String outcome = record(payload);
        operation.write(outcome, Map.of("eventId", envelope.eventId().toString()));
    }

    private String record(CourseCompletedPayload payload) {
        if (!payload.isComplete()) {
            return "rejected";
        }
        ModuleCompletion.Key key = new ModuleCompletion.Key(payload.personId(), payload.courseId(), payload.activityId());
        if (completions.existsById(key)) {
            return "unchanged";
        }
        completions.save(new ModuleCompletion(payload.personId(), payload.courseId(), payload.activityId(), payload.completedOn()));
        return "success";
    }
}
