package com.lighthouse.learning.platform.audit;

import com.lighthouse.learning.platform.security.AuthenticatedUser;
import com.lighthouse.learning.platform.web.CorrelationId;
import java.time.Clock;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class AuditService {

    private final AuditEventRepository events;
    private final Clock clock;

    public void record(AuthenticatedUser user, String action, String targetType, String targetId, String outcome,
            Map<String, String> details) {
        save(AuditActor.of(user), new AuditEntry(action, targetType, targetId, outcome, details));
    }

    public void recordSystem(String action, String targetType, String targetId, String outcome, Map<String, String> details) {
        save(AuditActor.SYSTEM, new AuditEntry(action, targetType, targetId, outcome, details));
    }

    private void save(AuditActor actor, AuditEntry entry) {
        events.save(new AuditEvent(clock.instant(), CorrelationId.current(), actor, entry));
    }
}
