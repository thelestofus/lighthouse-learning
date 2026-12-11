package com.lighthouse.learning.platform.messaging;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;

import com.lighthouse.learning.support.AbstractIntegrationTest;
import com.lighthouse.learning.support.TestEvents;
import java.time.Duration;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.amqp.core.Message;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import tools.jackson.databind.json.JsonMapper;

@ExtendWith(OutputCaptureExtension.class)
class EventConsumerIntegrationTest extends AbstractIntegrationTest {

    @Autowired
    private FailingEventHandler failing;

    @Autowired
    private InfrastructureFailingEventHandler infrastructure;

    @Autowired
    private EventProcessor processor;

    @Autowired
    private JsonMapper mapper;

    @BeforeEach
    void resetHandlers() {
        failing.reset();
        infrastructure.failFirst(0);
    }

    @Test
    void redeliversAFailingHandlerAndDeadLettersAfterTheFifthDelivery(CapturedOutput output) {
        UUID eventId = UUID.randomUUID();

        send(FailingEventHandler.EVENT_TYPE, TestEvents.complianceEvent(eventId, FailingEventHandler.EVENT_TYPE, Instant.now(), "{\"any\":true}"));

        Message dead = receiveDeadLetter();
        assertThat(dead.getMessageProperties().getMessageId()).isEqualTo(eventId.toString());
        assertThat(failing.calls()).isEqualTo(5);
        assertThat(count("processed_event")).isZero();
        assertThat(output.getAll()).contains("\"deliveryAttempt\":5").contains("\"outcome\":\"dead_lettered\"");
    }

    @Test
    void sendsAnUnparseableMessageStraightToTheDeadLetterQueue() {
        UUID messageId = UUID.randomUUID();

        send("compliance.poison", TestEvents.raw("not json", messageId));

        assertThat(receiveDeadLetter().getMessageProperties().getMessageId()).isEqualTo(messageId.toString());
    }

    @Test
    void sendsAnUnknownSchemaVersionStraightToTheDeadLetterQueue() {
        UUID eventId = UUID.randomUUID();
        String body = "{\"eventId\":\"" + eventId + "\",\"eventType\":\"compliance.test.failing\",\"schemaVersion\":2,"
                + "\"occurredAt\":\"2026-12-01T10:00:00Z\",\"producer\":\"compliance\",\"correlationId\":\"corr-12345678\","
                + "\"payload\":{}}";

        send(FailingEventHandler.EVENT_TYPE, TestEvents.raw(body, eventId));

        assertThat(receiveDeadLetter().getMessageProperties().getMessageId()).isEqualTo(eventId.toString());
        assertThat(failing.calls()).isZero();
    }

    @Test
    void sendsAnEventTypeWithoutHandlerToTheDeadLetterQueue() {
        UUID eventId = UUID.randomUUID();

        send("compliance.unknown.type", TestEvents.complianceEvent(eventId, "compliance.unknown.type", Instant.now(), "{}"));

        assertThat(receiveDeadLetter().getMessageProperties().getMessageId()).isEqualTo(eventId.toString());
    }

    @Test
    void retriesInfrastructureFailuresWithoutCountingThemTowardTheDeliveryLimit(CapturedOutput output) {
        UUID eventId = UUID.randomUUID();
        infrastructure.failFirst(7);

        send(InfrastructureFailingEventHandler.EVENT_TYPE, TestEvents.complianceEvent(eventId,
                InfrastructureFailingEventHandler.EVENT_TYPE, Instant.now(), "{\"any\":true}"));

        await().atMost(Duration.ofSeconds(60)).untilAsserted(() -> assertThat(count("processed_event")).isEqualTo(1));
        assertThat(infrastructure.calls()).isEqualTo(8);
        assertThat(rabbit.receive(MessagingNames.COMPLIANCE_EVENTS_DEAD_LETTER_QUEUE)).isNull();
        assertThat(output.getAll()).contains("\"reason\":\"infrastructure_unavailable\"").doesNotContain("\"outcome\":\"dead_lettered\"");
    }

    @Test
    void failsAConcurrentDuplicateFastAsDuplicateInsteadOfRunningTheHandlerTwice() throws Exception {
        UUID eventId = UUID.randomUUID();
        CountDownLatch entered = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        AtomicInteger handled = new AtomicInteger();
        EventHandler blocking = new EventHandler() {
            @Override
            public String eventType() {
                return "compliance.test.blocking";
            }

            @Override
            public void handle(EventEnvelope envelope) {
                handled.incrementAndGet();
                entered.countDown();
                await().atMost(Duration.ofSeconds(20)).until(() -> release.getCount() == 0);
            }
        };
        EventEnvelope envelope = new EventEnvelope(eventId, blocking.eventType(), 1, Instant.now(), "compliance", "corr-12345678",
                mapper.readTree("{}"));
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            Future<?> first = executor.submit(() -> processor.process(envelope, blocking));
            assertThat(entered.await(20, TimeUnit.SECONDS)).isTrue();
            Future<?> second = executor.submit(() -> processor.process(envelope, blocking));
            await().during(Duration.ofSeconds(1)).atMost(Duration.ofSeconds(5)).until(() -> !second.isDone());
            release.countDown();

            first.get(20, TimeUnit.SECONDS);
            assertThatThrownBy(() -> second.get(20, TimeUnit.SECONDS)).hasCauseInstanceOf(DuplicateEventException.class);
        } finally {
            executor.shutdownNow();
        }
        assertThat(handled.get()).isEqualTo(1);
        assertThat(count("processed_event")).isEqualTo(1);
    }

    private void send(String routingKey, Message message) {
        rabbit.send(MessagingNames.EVENTS_EXCHANGE, routingKey, message);
    }

    private Message receiveDeadLetter() {
        return await().atMost(Duration.ofSeconds(30))
                .until(() -> rabbit.receive(MessagingNames.COMPLIANCE_EVENTS_DEAD_LETTER_QUEUE), Objects::nonNull);
    }
}
