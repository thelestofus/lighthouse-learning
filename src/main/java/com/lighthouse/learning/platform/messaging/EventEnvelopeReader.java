package com.lighthouse.learning.platform.messaging;

import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

@Component
@RequiredArgsConstructor
public class EventEnvelopeReader {

    private final JsonMapper mapper;

    public Optional<EventEnvelope> read(byte[] body) {
        try {
            return Optional.ofNullable(mapper.readValue(body, EventEnvelope.class)).filter(EventEnvelopeReader::isSupported);
        } catch (JacksonException exception) {
            return Optional.empty();
        }
    }

    private static boolean isSupported(EventEnvelope envelope) {
        return envelope.eventId() != null
                && envelope.eventType() != null && !envelope.eventType().isBlank()
                && envelope.schemaVersion() == MessagingNames.SCHEMA_VERSION
                && envelope.payload() != null && !envelope.payload().isNull();
    }
}
