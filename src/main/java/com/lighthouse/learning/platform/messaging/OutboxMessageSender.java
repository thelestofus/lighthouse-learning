package com.lighthouse.learning.platform.messaging;

import java.time.Duration;
import java.time.temporal.ChronoUnit;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import lombok.RequiredArgsConstructor;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageBuilder;
import org.springframework.amqp.core.MessageDeliveryMode;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

@Component
@RequiredArgsConstructor
public class OutboxMessageSender {

    private static final Duration CONFIRM_TIMEOUT = Duration.ofSeconds(5);

    private final RabbitTemplate rabbit;
    private final JsonMapper mapper;

    public void sendAndAwaitConfirm(OutboxEvent event) {
        CorrelationData confirmation = new CorrelationData(event.getId().toString());
        rabbit.send(MessagingNames.EVENTS_EXCHANGE, event.getEventType(), message(event), confirmation);
        requireAck(confirmation);
    }

    private Message message(OutboxEvent event) {
        EventEnvelope envelope = new EventEnvelope(event.getId(), event.getEventType(), MessagingNames.SCHEMA_VERSION,
                event.getCreatedAt().truncatedTo(ChronoUnit.MILLIS), MessagingNames.PRODUCER, event.getCorrelationId(),
                mapper.readTree(event.getPayload()));
        return MessageBuilder.withBody(mapper.writeValueAsBytes(envelope))
                .setMessageId(event.getId().toString())
                .setType(event.getEventType())
                .setContentType(MessageProperties.CONTENT_TYPE_JSON)
                .setDeliveryMode(MessageDeliveryMode.PERSISTENT)
                .setHeader(MessagingNames.CORRELATION_HEADER, event.getCorrelationId())
                .build();
    }

    private void requireAck(CorrelationData confirmation) {
        try {
            CorrelationData.Confirm confirm = confirmation.getFuture().get(CONFIRM_TIMEOUT.toMillis(), TimeUnit.MILLISECONDS);
            if (confirmation.getReturned() != null) {
                throw new EventPublishException("Broker returned the message as unroutable");
            }
            if (!confirm.isAck()) {
                throw new EventPublishException("Broker negatively acknowledged the message");
            }
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new EventPublishException("Interrupted while waiting for the publisher confirm", exception);
        } catch (ExecutionException | TimeoutException exception) {
            throw new EventPublishException("Publisher confirm was not received", exception);
        }
    }
}
