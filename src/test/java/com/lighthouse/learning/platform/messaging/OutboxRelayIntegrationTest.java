package com.lighthouse.learning.platform.messaging;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import com.lighthouse.learning.platform.web.CorrelationId;
import com.lighthouse.learning.support.AbstractIntegrationTest;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Map;
import java.util.function.Supplier;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.slf4j.MDC;
import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageDeliveryMode;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@ExtendWith(OutputCaptureExtension.class)
class OutboxRelayIntegrationTest extends AbstractIntegrationTest {

    private static final String TEST_QUEUE = "test.learning-events";
    private static final String EVENT_TYPE = "learning.request.changed";

    @Autowired
    private EventPublisher publisher;

    @Autowired
    private TransactionTemplate transactions;

    @Autowired
    private JsonMapper mapper;

    @BeforeEach
    void bindTestQueue() {
        admin.declareQueue(new Queue(TEST_QUEUE));
        Binding binding = BindingBuilder.bind(new Queue(TEST_QUEUE)).to(new TopicExchange(MessagingNames.EVENTS_EXCHANGE))
                .with("learning.#");
        admin.declareBinding(binding);
        admin.purgeQueue(TEST_QUEUE, false);
    }

    @Test
    void neverPublishesAnEventWrittenInARolledBackTransaction() {
        transactions.executeWithoutResult(status -> {
            publisher.publish(EVENT_TYPE, Map.of("requestId", "rolled-back"));
            status.setRollbackOnly();
        });

        await().during(Duration.ofSeconds(3)).atMost(Duration.ofSeconds(8)).untilAsserted(() -> {
            assertThat(count("outbox_event")).isZero();
            assertThat(rabbit.receive(TEST_QUEUE)).isNull();
        });
    }

    @Test
    void publishesACommittedEventOnceWithCorrelationHeaderAndMessageId() throws Exception {
        String eventId = publishCommitted("corr-12345678", Map.of("requestId", "r-1"));

        Message message = rabbit.receive(TEST_QUEUE, 10_000);

        assertThat(message).isNotNull();
        assertThat(message.getMessageProperties().getMessageId()).isEqualTo(eventId);
        assertThat(message.getMessageProperties().getType()).isEqualTo(EVENT_TYPE);
        assertThat(message.getMessageProperties().getContentType()).isEqualTo("application/json");
        assertThat(message.getMessageProperties().getReceivedDeliveryMode()).isEqualTo(MessageDeliveryMode.PERSISTENT);
        assertThat(message.getMessageProperties().<String>getHeader("x-correlation-id")).isEqualTo("corr-12345678");
        JsonNode body = mapper.readTree(new String(message.getBody(), StandardCharsets.UTF_8));
        assertThat(body.get("eventId").asString()).isEqualTo(eventId);
        assertThat(body.get("eventType").asString()).isEqualTo(EVENT_TYPE);
        assertThat(body.get("schemaVersion").asInt()).isEqualTo(1);
        assertThat(body.get("producer").asString()).isEqualTo("learning");
        assertThat(body.get("correlationId").asString()).isEqualTo("corr-12345678");
        assertThat(body.get("payload").get("requestId").asString()).isEqualTo("r-1");
        await().atMost(Duration.ofSeconds(5)).untilAsserted(() -> assertThat(sentCount()).isEqualTo(1));
        assertThat(rabbit.receive(TEST_QUEUE, 2_000)).isNull();
    }

    @Test
    void retriesWhileTheBrokerIsDownAndPublishesWhenItIsBack() {
        String eventId = pauseBrokerWhile(() -> {
            String id = publishCommitted("corr-87654321", Map.of("requestId", "r-2"));
            await().atMost(Duration.ofSeconds(30)).untilAsserted(() -> assertThat(attempts(id)).isGreaterThanOrEqualTo(1));
            return id;
        });

        await().atMost(Duration.ofSeconds(60)).untilAsserted(() -> assertThat(sentCount()).isEqualTo(1));
        Message message = rabbit.receive(TEST_QUEUE, 10_000);
        assertThat(message).isNotNull();
        assertThat(message.getMessageProperties().getMessageId()).isEqualTo(eventId);
        assertThat(attempts(eventId)).isGreaterThanOrEqualTo(1);
    }

    @Test
    void keepsAnUnroutableEventUnsentAndRetriesIt(CapturedOutput output) {
        String eventId = transactions.execute(status -> publisher.publish("unrouted.event.type", Map.of("requestId", "r-3"))).toString();

        await().atMost(Duration.ofSeconds(30)).untilAsserted(() -> assertThat(attempts(eventId)).isGreaterThanOrEqualTo(1));
        assertThat(sentCount()).isZero();
        assertThat(output.getAll()).contains("\"outcome\":\"retry\"").contains("\"errorClass\":\"" + EventPublishException.class.getName() + "\"");
    }

    @Test
    void stopsTheBatchAtTheFirstBrokerFailureAndTouchesOnlyOneRow() {
        pauseBrokerWhile(() -> {
            publishCommitted("corr-11111111", Map.of("requestId", "r-4"));
            publishCommitted("corr-22222222", Map.of("requestId", "r-5"));
            publishCommitted("corr-33333333", Map.of("requestId", "r-6"));
            await().atMost(Duration.ofSeconds(12)).until(() -> failedRows() >= 1);
            assertThat(failedRows()).isEqualTo(1);
            return null;
        });
    }

    private int failedRows() {
        Integer total = jdbc.queryForObject("SELECT count(*) FROM learning.outbox_event WHERE attempts > 0", Integer.class);
        return total == null ? 0 : total;
    }

    private String publishCommitted(String correlationId, Map<String, String> payload) {
        MDC.put(CorrelationId.MDC_KEY, correlationId);
        try {
            return transactions.execute(status -> publisher.publish(EVENT_TYPE, payload)).toString();
        } finally {
            MDC.remove(CorrelationId.MDC_KEY);
        }
    }

    private <T> T pauseBrokerWhile(Supplier<T> action) {
        RABBIT.getDockerClient().pauseContainerCmd(RABBIT.getContainerId()).exec();
        try {
            return action.get();
        } finally {
            RABBIT.getDockerClient().unpauseContainerCmd(RABBIT.getContainerId()).exec();
        }
    }

    private int sentCount() {
        Integer total = jdbc.queryForObject("SELECT count(*) FROM learning.outbox_event WHERE sent_at IS NOT NULL", Integer.class);
        return total == null ? 0 : total;
    }

    private int attempts(String eventId) {
        Integer attempts = jdbc.queryForObject("SELECT attempts FROM learning.outbox_event WHERE id = ?::uuid", Integer.class,
                eventId);
        return attempts == null ? 0 : attempts;
    }
}
