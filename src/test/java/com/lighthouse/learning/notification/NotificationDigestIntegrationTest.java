package com.lighthouse.learning.notification;

import static org.assertj.core.api.Assertions.assertThat;

import com.lighthouse.learning.platform.messaging.MessagingNames;
import com.lighthouse.learning.request.AbstractRequestIntegrationTest;
import com.lighthouse.learning.support.TestEvents;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.Message;
import org.springframework.beans.factory.annotation.Autowired;

class NotificationDigestIntegrationTest extends AbstractRequestIntegrationTest {

    private static final String EVENT_TYPE = "compliance.obligation.transitioned";
    private static final Instant DAY_START = Instant.parse("2026-12-10T00:00:00Z");
    private static final Instant DAY_MIDDLE = Instant.parse("2026-12-10T10:00:00Z");
    private static final Instant NEXT_DAY = Instant.parse("2026-12-11T00:30:00Z");

    @Autowired
    private NotificationDigestService digests;

    @BeforeEach
    void useDailyFrequency() {
        jdbc.update("UPDATE learning.notification_settings SET transition_frequency = 'DAILY'");
    }

    @Test
    void queuesOneDigestItemInsteadOfANotificationAndIgnoresRedelivery() {
        UUID eventId = UUID.randomUUID();
        send(transition(eventId, EMPLOYEE, "COMPLIANT", "AT_RISK"));
        send(transition(eventId, EMPLOYEE, "COMPLIANT", "AT_RISK"));
        send(transition(UUID.randomUUID(), OTHER_EMPLOYEE, "COMPLIANT", "AT_RISK"));
        awaitEvents(2);

        assertThat(count("notification")).isZero();
        assertThat(count("notification_digest_item")).isEqualTo(2);
    }

    @Test
    void createsNotificationsImmediatelyWhenTheFrequencyIsImmediate() {
        jdbc.update("UPDATE learning.notification_settings SET transition_frequency = 'IMMEDIATE'");
        UUID eventId = UUID.randomUUID();
        send(transition(eventId, EMPLOYEE, "COMPLIANT", "AT_RISK"));
        send(transition(eventId, EMPLOYEE, "COMPLIANT", "AT_RISK"));
        awaitEvents(1);

        assertThat(notifications(EMPLOYEE, "OBLIGATION_AT_RISK")).isEqualTo(1);
        assertThat(count("notification_digest_item")).isZero();
    }

    @Test
    void flushesNothingBeforeTheDayEnds() {
        insertItem(EMPLOYEE, "OBLIGATION_AT_RISK", DAY_MIDDLE);

        assertThat(digests.flushBatch(DAY_MIDDLE)).isZero();
        assertThat(digests.flushBatch(Instant.parse("2026-12-10T23:59:59Z"))).isZero();
        assertThat(count("notification")).isZero();
        assertThat(pendingItems()).isEqualTo(1);
    }

    @Test
    void flushesOneDigestPerRecipientWithExactCountsOnTheNextDayAndOnlyOnce() {
        insertItem(EMPLOYEE, "OBLIGATION_AT_RISK", DAY_START);
        insertItem(EMPLOYEE, "OBLIGATION_AT_RISK", DAY_MIDDLE);
        insertItem(EMPLOYEE, "OBLIGATION_OVERDUE", DAY_MIDDLE);
        insertItem(OTHER_EMPLOYEE, "OBLIGATION_OVERDUE", DAY_MIDDLE);

        assertThat(digests.flushBatch(NEXT_DAY)).isEqualTo(2);

        assertThat(count("notification")).isEqualTo(2);
        assertThat(digestParams(EMPLOYEE)).isEqualTo("2026-12-10|2|1");
        assertThat(digestParams(OTHER_EMPLOYEE)).isEqualTo("2026-12-10|0|1");
        assertThat(pendingItems()).isZero();
        assertThat(digests.flushBatch(NEXT_DAY)).isZero();
        assertThat(count("notification")).isEqualTo(2);
    }

    @Test
    void createsOneDigestPerRecipientAndDayEvenWhenTheItemsExceedOneBatch() {
        jdbc.update("""
                INSERT INTO learning.notification_digest_item (id, recipient_person_id, type, params, source_event_id, created_at)
                SELECT gen_random_uuid(), ?, CASE WHEN n % 5 = 0 THEN 'OBLIGATION_OVERDUE' ELSE 'OBLIGATION_AT_RISK' END, '{}',
                    gen_random_uuid(), ?::timestamptz + (n || ' seconds')::interval
                FROM generate_series(1, 250) AS n
                """, EMPLOYEE, DAY_START.toString());
        insertItem(OTHER_EMPLOYEE, "OBLIGATION_AT_RISK", DAY_MIDDLE);
        insertItem(MANAGER, "OBLIGATION_OVERDUE", DAY_MIDDLE);

        assertThat(digests.flushBatch(NEXT_DAY)).isEqualTo(3);

        assertThat(notifications(EMPLOYEE, "OBLIGATION_DIGEST")).isEqualTo(1);
        assertThat(digestParams(EMPLOYEE)).isEqualTo("2026-12-10|200|50");
        assertThat(count("notification")).isEqualTo(3);
        assertThat(pendingItems()).isZero();
    }

    @Test
    void splitsDigestDaysAcrossBatchesWithoutLosingAny() {
        jdbc.update("""
                INSERT INTO learning.notification_digest_item (id, recipient_person_id, type, params, source_event_id, created_at)
                SELECT gen_random_uuid(), gen_random_uuid(), 'OBLIGATION_AT_RISK', '{}', gen_random_uuid(), ?::timestamptz
                FROM generate_series(1, 205)
                """, DAY_MIDDLE.toString());

        assertThat(digests.flushBatch(NEXT_DAY)).isEqualTo(NotificationDigestService.BATCH_SIZE);
        assertThat(digests.flushBatch(NEXT_DAY)).isEqualTo(5);
        assertThat(digests.flushBatch(NEXT_DAY)).isZero();

        assertThat(count("notification")).isEqualTo(205);
        assertThat(pendingItems()).isZero();
    }

    @Test
    void marksLateItemsOfAnAlreadyDigestedDayWithoutASecondDigest() {
        insertItem(EMPLOYEE, "OBLIGATION_AT_RISK", DAY_MIDDLE);
        assertThat(digests.flushBatch(NEXT_DAY)).isEqualTo(1);
        insertItem(EMPLOYEE, "OBLIGATION_OVERDUE", DAY_MIDDLE);

        assertThat(digests.flushBatch(NEXT_DAY)).isEqualTo(1);

        assertThat(count("notification")).isEqualTo(1);
        assertThat(digestParams(EMPLOYEE)).isEqualTo("2026-12-10|1|0");
        assertThat(pendingItems()).isZero();
    }

    @Test
    void deliversLeftoverItemsAfterTheFrequencyReturnsToImmediate() {
        insertItem(EMPLOYEE, "OBLIGATION_AT_RISK", DAY_MIDDLE);
        jdbc.update("UPDATE learning.notification_settings SET transition_frequency = 'IMMEDIATE'");

        assertThat(digests.flushBatch(NEXT_DAY)).isEqualTo(1);

        assertThat(notifications(EMPLOYEE, "OBLIGATION_DIGEST")).isEqualTo(1);
    }

    private void insertItem(UUID recipient, String type, Instant createdAt) {
        jdbc.update("""
                INSERT INTO learning.notification_digest_item (id, recipient_person_id, type, params, source_event_id, created_at)
                VALUES (?, ?, ?, '{}', ?, ?::timestamptz)
                """, UUID.randomUUID(), recipient, type, UUID.randomUUID(), createdAt.toString());
    }

    private int pendingItems() {
        Integer total = jdbc.queryForObject("SELECT count(*) FROM learning.notification_digest_item WHERE digested_at IS NULL",
                Integer.class);
        return total == null ? 0 : total;
    }

    private String digestParams(UUID recipient) {
        return jdbc.queryForObject("""
                SELECT (params::jsonb ->> 'day') || '|' || (params::jsonb ->> 'atRisk') || '|' || (params::jsonb ->> 'overdue')
                FROM learning.notification WHERE recipient_person_id = ? AND type = 'OBLIGATION_DIGEST'
                """, String.class, recipient);
    }

    private void send(Message message) {
        rabbit.send(MessagingNames.EVENTS_EXCHANGE, EVENT_TYPE, message);
    }

    private static Message transition(UUID eventId, UUID personId, String from, String to) {
        String payload = "{\"runId\":\"%s\",\"personId\":\"%s\",\"courseId\":\"%s\",\"from\":\"%s\",\"to\":\"%s\",\"deadline\":null}"
                .formatted(UUID.randomUUID(), personId, FREE_COURSE, from, to);
        return TestEvents.complianceEvent(eventId, EVENT_TYPE, Instant.now(), payload);
    }
}
