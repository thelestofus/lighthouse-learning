package com.lighthouse.learning.notification;

import com.lighthouse.learning.people.PeopleDirectory;
import com.lighthouse.learning.platform.logging.OperationLog;
import com.lighthouse.learning.platform.messaging.EventEnvelope;
import com.lighthouse.learning.platform.messaging.EventHandler;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

@Component
@RequiredArgsConstructor
@Slf4j
class ObligationTransitionedHandler implements EventHandler {

    static final String AT_RISK = "OBLIGATION_AT_RISK";
    static final String OVERDUE = "OBLIGATION_OVERDUE";

    private static final Map<String, String> NOTIFICATION_TYPES = Map.of("AT_RISK", AT_RISK, "NON_COMPLIANT", OVERDUE);

    private final NotificationService notifications;
    private final NotificationDigestService digests;
    private final NotificationSettingsService settings;
    private final PeopleDirectory directory;
    private final JsonMapper mapper;

    @Override
    public String eventType() {
        return "compliance.obligation.transitioned";
    }

    @Override
    public void handle(EventEnvelope envelope) {
        OperationLog operation = OperationLog.start(log, "obligation.transition.notify");
        ObligationTransitionedPayload payload = mapper.treeToValue(envelope.payload(), ObligationTransitionedPayload.class);
        if (payload.personId() == null || payload.courseId() == null) {
            operation.write("rejected", Map.of("reason", "missing_person_or_course"));
            return;
        }
        Optional<String> type = Optional.ofNullable(payload.to()).map(NOTIFICATION_TYPES::get);
        if (type.isEmpty()) {
            operation.write("rejected", Map.of("reason", "unknown_target_status", "courseId", String.valueOf(payload.courseId())));
            return;
        }
        if (directory.peopleOf(Set.of(payload.personId())).isEmpty()) {
            operation.write("skipped", Map.of("reason", "person_not_in_directory", "courseId", String.valueOf(payload.courseId())));
            return;
        }
        deliver(payload, type.get(), envelope);
        operation.success(Map.of("courseId", String.valueOf(payload.courseId())));
    }

    private void deliver(ObligationTransitionedPayload payload, String type, EventEnvelope envelope) {
        if (settings.transitionFrequency() == TransitionFrequency.DAILY) {
            digests.enqueue(payload.personId(), type, paramsOf(payload), envelope.eventId());
            return;
        }
        notifications.notify(payload.personId(), type, paramsOf(payload), envelope.eventId());
    }

    private static Map<String, String> paramsOf(ObligationTransitionedPayload payload) {
        Map<String, String> params = new HashMap<>();
        params.put("courseId", payload.courseId());
        params.put("from", payload.from());
        params.put("to", payload.to());
        if (payload.deadline() != null) {
            params.put("deadline", payload.deadline());
        }
        return params;
    }
}
