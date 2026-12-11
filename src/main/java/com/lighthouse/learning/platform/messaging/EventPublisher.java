package com.lighthouse.learning.platform.messaging;

import com.lighthouse.learning.platform.web.CorrelationId;
import java.time.Clock;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

@Service
@RequiredArgsConstructor
public class EventPublisher {

    private final OutboxEventRepository outbox;
    private final JsonMapper mapper;
    private final Clock clock;

    @Transactional(propagation = Propagation.MANDATORY)
    public UUID publish(String eventType, Object payload) {
        OutboxEvent event = OutboxEvent.create(eventType, mapper.writeValueAsString(payload), CorrelationId.current(),
                clock.instant());
        return outbox.save(event).getId();
    }
}
