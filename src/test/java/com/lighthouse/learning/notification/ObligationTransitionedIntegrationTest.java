package com.lighthouse.learning.notification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import com.lighthouse.learning.platform.messaging.MessagingNames;
import com.lighthouse.learning.request.AbstractRequestIntegrationTest;
import com.lighthouse.learning.support.TestEvents;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.Message;

class ObligationTransitionedIntegrationTest extends AbstractRequestIntegrationTest {

    private static final String EVENT_TYPE = "compliance.obligation.transitioned";

    @Test
    void createsOneAtRiskNotificationForTheRightPerson() {
        send(transition(UUID.randomUUID(), EMPLOYEE, "COMPLIANT", "AT_RISK", "\"2026-12-20\""));
        awaitEvents(1);

        assertThat(notifications(EMPLOYEE, "OBLIGATION_AT_RISK")).isEqualTo(1);
        assertThat(count("notification")).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT (p ->> 'courseId') || '|' || (p ->> 'deadline') || '|' || (p ->> 'from') || '|' "
                + "|| (p ->> 'to') FROM (SELECT params::jsonb AS p FROM learning.notification) n", String.class))
                .isEqualTo(FREE_COURSE + "|2026-12-20|COMPLIANT|AT_RISK");
    }

    @Test
    void createsOneOverdueNotificationForANonCompliantTransition() {
        send(transition(UUID.randomUUID(), OTHER_EMPLOYEE, "AT_RISK", "NON_COMPLIANT", "\"2026-12-01\""));
        awaitEvents(1);

        assertThat(notifications(OTHER_EMPLOYEE, "OBLIGATION_OVERDUE")).isEqualTo(1);
        assertThat(count("notification")).isEqualTo(1);
    }

    @Test
    void createsOneNotificationWhenTheSameEventIsDeliveredTwice() {
        UUID eventId = UUID.randomUUID();
        send(transition(eventId, EMPLOYEE, "COMPLIANT", "AT_RISK", "\"2026-12-20\""));
        send(transition(eventId, EMPLOYEE, "COMPLIANT", "AT_RISK", "\"2026-12-20\""));
        send(transition(UUID.randomUUID(), OTHER_EMPLOYEE, "COMPLIANT", "AT_RISK", "\"2026-12-20\""));
        awaitEvents(2);

        assertThat(notifications(EMPLOYEE, "OBLIGATION_AT_RISK")).isEqualTo(1);
        assertThat(count("notification")).isEqualTo(2);
    }

    @Test
    void createsTwoNotificationsWhenTheSameObligationWorsens() {
        send(transition(UUID.randomUUID(), EMPLOYEE, "COMPLIANT", "AT_RISK", "\"2026-12-20\""));
        send(transition(UUID.randomUUID(), EMPLOYEE, "AT_RISK", "NON_COMPLIANT", "\"2026-12-20\""));
        awaitEvents(2);

        assertThat(notifications(EMPLOYEE, "OBLIGATION_AT_RISK")).isEqualTo(1);
        assertThat(notifications(EMPLOYEE, "OBLIGATION_OVERDUE")).isEqualTo(1);
    }

    @Test
    void acknowledgesAnUnknownTargetStatusWithoutANotification() {
        send(transition(UUID.randomUUID(), EMPLOYEE, "AT_RISK", "COMPLIANT", "\"2026-12-20\""));
        awaitEvents(1);

        assertThat(count("notification")).isZero();
        assertDeadLetterQueueIsEmpty();
    }

    @Test
    void acknowledgesAPersonMissingFromTheDirectoryWithoutANotification() {
        send(transition(UUID.randomUUID(), UUID.randomUUID(), "COMPLIANT", "AT_RISK", "\"2026-12-20\""));
        awaitEvents(1);

        assertThat(count("notification")).isZero();
        assertDeadLetterQueueIsEmpty();
    }

    @Test
    void storesTheNotificationWithoutADeadlineWhenTheEventHasNone() {
        send(transition(UUID.randomUUID(), EMPLOYEE, "COMPLIANT", "AT_RISK", "null"));
        awaitEvents(1);

        assertThat(jdbc.queryForObject("SELECT (params::jsonb ->> 'deadline') IS NULL FROM learning.notification",
                Boolean.class)).isTrue();
    }

    private void assertDeadLetterQueueIsEmpty() {
        await().during(Duration.ofSeconds(1)).atMost(Duration.ofSeconds(3)).untilAsserted(
                () -> assertThat(admin.getQueueInfo("learning.compliance-events.dlq").getMessageCount()).isZero());
    }

    private void send(Message message) {
        rabbit.send(MessagingNames.EVENTS_EXCHANGE, EVENT_TYPE, message);
    }

    private static Message transition(UUID eventId, UUID personId, String from, String to, String deadline) {
        String payload = "{\"runId\":\"%s\",\"personId\":\"%s\",\"courseId\":\"%s\",\"from\":\"%s\",\"to\":\"%s\",\"deadline\":%s}"
                .formatted(UUID.randomUUID(), personId, FREE_COURSE, from, to, deadline);
        return TestEvents.complianceEvent(eventId, EVENT_TYPE, Instant.now(), payload);
    }
}
