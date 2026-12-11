package com.lighthouse.learning.platform.messaging;

import java.time.Clock;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class EventProcessor {

    private final ProcessedEventRepository processed;
    private final Clock clock;

    @Transactional
    public void process(EventEnvelope envelope, EventHandler handler) {
        recordAsProcessed(envelope);
        handler.handle(envelope);
    }

    private void recordAsProcessed(EventEnvelope envelope) {
        try {
            processed.saveAndFlush(new ProcessedEvent(envelope.eventId(), envelope.eventType(), clock.instant()));
        } catch (DataIntegrityViolationException exception) {
            throw new DuplicateEventException(exception);
        }
    }
}
