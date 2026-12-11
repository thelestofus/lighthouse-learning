package com.lighthouse.learning.request;

import java.time.Clock;
import java.time.Duration;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

@Service
@RequiredArgsConstructor
class IdempotencyService {

    static final Duration RETENTION = Duration.ofHours(24);

    private final IdempotencyRepository records;
    private final JsonMapper mapper;
    private final Clock clock;

    @Transactional(propagation = Propagation.MANDATORY)
    Optional<RequestView> replay(String subject, String idempotencyKey, String requestId) {
        IdempotencyRecord.Key key = new IdempotencyRecord.Key(subject, idempotencyKey, requestId);
        Optional<IdempotencyRecord> found = records.findById(key);
        if (found.isPresent() && isExpired(found.get())) {
            records.delete(found.get());
            records.flush();
            return Optional.empty();
        }
        return found.map(record -> mapper.readValue(record.getResponse(), RequestView.class));
    }

    @Transactional(propagation = Propagation.MANDATORY)
    void remember(String subject, String idempotencyKey, String requestId, RequestView response) {
        records.save(new IdempotencyRecord(subject, idempotencyKey, requestId, mapper.writeValueAsString(response),
                clock.instant()));
    }

    private boolean isExpired(IdempotencyRecord record) {
        return record.getCreatedAt().plus(RETENTION).isBefore(clock.instant());
    }
}
