package com.lighthouse.learning.notification;

import static org.assertj.core.api.Assertions.assertThat;

import com.lighthouse.learning.platform.security.LighthouseRole;
import com.lighthouse.learning.support.AbstractMigrationIntegrationTest;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

class RecipientRoleMigrationIntegrationTest extends AbstractMigrationIntegrationTest {

    private static final UUID RECIPIENT = UUID.fromString("00000000-0000-0000-0000-0000000000b2");

    @Autowired
    private NotificationService notifications;

    @Test
    void backfillsTheRoleOfPendingApprovalNoticesFromTheStageTheyWaitedFor() {
        migrateTo("13");
        jdbc.update("INSERT INTO migration_check.course VALUES ('C-1', 'P', 'pc', 'Course', NULL, 1, 10, true, 'https://x.invalid', 0)");
        insertRequest("R-1", "TRAINING");
        insertRequest("R-2", "FINANCE");
        insertDecision("R-1", 1, "MANAGER", "2026-03-01 10:05:00+00");
        insertDecision("R-2", 1, "MANAGER", "2026-03-01 10:05:00+00");
        insertDecision("R-2", 2, "TRAINING", "2026-03-01 11:00:00+00");
        UUID managerNotice = insertNotice("APPROVAL_PENDING", "R-1", "2026-03-01 10:00:00+00");
        UUID trainingNotice = insertNotice("APPROVAL_PENDING", "R-2", "2026-03-01 10:05:00.1+00");
        UUID financeNotice = insertNotice("APPROVAL_PENDING", "R-2", "2026-03-01 11:00:00.1+00");
        UUID trainingStageNotice = insertNotice("APPROVAL_PENDING", "R-1", "2026-03-01 10:05:00.1+00");
        UUID otherNotice = insertNotice("REQUEST_APPROVED", "R-1", "2026-03-01 10:05:00.1+00");

        migrateToLatest();

        assertThat(roleOf(managerNotice)).isEqualTo("MANAGER");
        assertThat(roleOf(trainingNotice)).isEqualTo("TRAINING");
        assertThat(roleOf(financeNotice)).isEqualTo("FINANCE");
        assertThat(roleOf(trainingStageNotice)).isEqualTo("TRAINING");
        assertThat(roleOf(otherNotice)).isNull();
    }

    @Test
    void doesNotDuplicateALegacyNoticeWithoutRoleWhenTheEventIsRedelivered() {
        UUID eventId = UUID.randomUUID();
        jdbc.update("INSERT INTO learning.notification (id, recipient_person_id, type, params, source_event_id, created_at) "
                + "VALUES (gen_random_uuid(), ?, 'APPROVAL_PENDING', '{}', ?, now())", RECIPIENT, eventId);

        notifications.notify(RECIPIENT, LighthouseRole.TRAINING, "APPROVAL_PENDING", Map.of(), eventId);

        assertThat(count("notification")).isEqualTo(1);
        notifications.notify(RECIPIENT, LighthouseRole.TRAINING, "APPROVAL_PENDING", Map.of(), UUID.randomUUID());
        assertThat(count("notification")).isEqualTo(2);
    }

    private void insertRequest(String requestId, String stage) {
        jdbc.update("INSERT INTO migration_check.training_request VALUES (?, gen_random_uuid(), 'C-1', current_date, 10, 'EUR', true, "
                + "'j', 'PENDING', ?, now(), now(), 0)", requestId, stage);
    }

    private void insertDecision(String requestId, int sequence, String stage, String decidedAt) {
        jdbc.update("INSERT INTO migration_check.approval_decision (id, request_id, sequence, stage, decision, decider_role, decided_at) "
                + "VALUES (gen_random_uuid(), ?, ?, ?, 'APPROVED', ?, ?::timestamptz)", requestId, sequence, stage, stage, decidedAt);
    }

    private UUID insertNotice(String type, String requestId, String createdAt) {
        UUID id = UUID.randomUUID();
        jdbc.update("INSERT INTO migration_check.notification (id, recipient_person_id, type, params, source_event_id, created_at) "
                + "VALUES (?, ?, ?, ?, gen_random_uuid(), ?::timestamptz)", id, RECIPIENT, type,
                "{\"requestId\":\"" + requestId + "\",\"state\":\"PENDING\"}", createdAt);
        return id;
    }

    private String roleOf(UUID id) {
        return jdbc.queryForObject("SELECT recipient_role FROM migration_check.notification WHERE id = ?", String.class, id);
    }
}
