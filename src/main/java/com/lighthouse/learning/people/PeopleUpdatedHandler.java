package com.lighthouse.learning.people;

import com.lighthouse.learning.platform.messaging.EventEnvelope;
import com.lighthouse.learning.platform.messaging.EventHandler;
import com.lighthouse.learning.platform.persistence.ProcessLockRepository;
import java.time.Instant;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.event.Level;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

@Component
@RequiredArgsConstructor
@Slf4j
public class PeopleUpdatedHandler implements EventHandler {

    private final PersonDirectoryRepository entries;
    private final ProcessLockRepository locks;
    private final JsonMapper mapper;

    @Override
    public String eventType() {
        return "compliance.people.updated";
    }

    @Override
    public void handle(EventEnvelope envelope) {
        PeopleUpdatedPayload payload = mapper.treeToValue(envelope.payload(), PeopleUpdatedPayload.class);
        if (payload.people() == null || payload.people().isEmpty()) {
            logRejected("empty_snapshot", Level.WARN);
            return;
        }
        locks.lockPeopleDirectory();
        if (isOlderThanStored(envelope.occurredAt())) {
            logRejected("stale_snapshot", Level.INFO);
            return;
        }
        replace(payload, envelope.occurredAt());
        logSuccess(payload.people().size());
    }

    private boolean isOlderThanStored(Instant occurredAt) {
        return entries.latestUpdate().filter(stored -> occurredAt.isBefore(stored)).isPresent();
    }

    private void replace(PeopleUpdatedPayload payload, Instant occurredAt) {
        entries.deleteAllInBatch();
        List<PersonDirectoryEntry> replacement = payload.people().stream()
                .map(person -> new PersonDirectoryEntry(payload.runId(), occurredAt, person))
                .toList();
        entries.saveAll(replacement);
    }

    private void logSuccess(int count) {
        log.atInfo()
                .addKeyValue("operation", "people.directory.replace")
                .addKeyValue("outcome", "success")
                .addKeyValue("count", count)
                .log("people.directory.replace");
    }

    private void logRejected(String reason, Level level) {
        log.atLevel(level)
                .addKeyValue("operation", "people.directory.replace")
                .addKeyValue("outcome", "rejected")
                .addKeyValue("reason", reason)
                .addKeyValue("count", 0)
                .log("people.directory.replace");
    }
}
