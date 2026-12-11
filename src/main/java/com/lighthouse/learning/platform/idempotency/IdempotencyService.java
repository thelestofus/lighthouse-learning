package com.lighthouse.learning.platform.idempotency;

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
public class IdempotencyService {

    static final Duration RETENTION = Duration.ofHours(24);

    private final IdempotencyRepository records;
    private final JsonMapper mapper;
    private final Clock clock;

    @Transactional(propagation = Propagation.MANDATORY)
    public <T> Optional<T> replay(String subject, String idempotencyKey, String scopeId, Class<T> responseType) {
        IdempotencyRecord.Key key = new IdempotencyRecord.Key(subject, idempotencyKey, scopeId);
        Optional<IdempotencyRecord> found = records.findById(key);
        if (found.isPresent() && isExpired(found.get())) {
            records.delete(found.get());
            records.flush();
            return Optional.empty();
        }
        return found.map(record -> mapper.readValue(record.getResponse(), responseType));
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void remember(String subject, String idempotencyKey, String scopeId, Object response) {
        records.save(new IdempotencyRecord(subject, idempotencyKey, scopeId, mapper.writeValueAsString(response),
                clock.instant()));
    }

    private boolean isExpired(IdempotencyRecord record) {
        return record.getCreatedAt().plus(RETENTION).isBefore(clock.instant());
    }
}
