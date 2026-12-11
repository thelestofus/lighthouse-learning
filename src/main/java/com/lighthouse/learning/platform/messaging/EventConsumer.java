package com.lighthouse.learning.platform.messaging;

import com.lighthouse.learning.platform.web.CorrelationId;
import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.slf4j.MDC;
import org.springframework.amqp.core.Message;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.dao.TransientDataAccessException;
import org.springframework.stereotype.Component;
import org.springframework.transaction.CannotCreateTransactionException;

@Component
public class EventConsumer {

    static final int MAX_DELIVERIES = 5;

    private final EventEnvelopeReader reader;
    private final EventProcessor processor;
    private final Map<String, EventHandler> handlers;
    private final Clock clock;

    public EventConsumer(EventEnvelopeReader reader, EventProcessor processor, List<EventHandler> handlers, Clock clock) {
        this.reader = reader;
        this.processor = processor;
        this.handlers = handlers.stream().collect(Collectors.toMap(EventHandler::eventType, Function.identity()));
        this.clock = clock;
    }

    public Settlement consume(Message message, String queue) {
        int attempt = deliveryAttempt(message);
        Optional<EventEnvelope> envelope = reader.read(message.getBody());
        if (envelope.isEmpty()) {
            new DeliveryLog(null, null, queue, attempt, clock).deadLettered("poison_message", null);
            return Settlement.DEAD_LETTER;
        }
        MDC.put(CorrelationId.MDC_KEY, CorrelationId.acceptOrCreate(envelope.get().correlationId()));
        try {
            DeliveryLog deliveryLog = new DeliveryLog(envelope.get().eventId(), envelope.get().eventType(), queue, attempt, clock);
            return handle(envelope.get(), attempt, deliveryLog);
        } finally {
            MDC.remove(CorrelationId.MDC_KEY);
        }
    }

    private Settlement handle(EventEnvelope envelope, int attempt, DeliveryLog deliveryLog) {
        EventHandler handler = handlers.get(envelope.eventType());
        if (handler == null) {
            deliveryLog.deadLettered("unhandled_event_type", null);
            return Settlement.DEAD_LETTER;
        }
        try {
            processor.process(envelope, handler);
            deliveryLog.success();
            return Settlement.ACKNOWLEDGE;
        } catch (DuplicateEventException exception) {
            deliveryLog.duplicate();
            return Settlement.ACKNOWLEDGE;
        } catch (UnhandledEventTypeException exception) {
            deliveryLog.deadLettered("unhandled_event_type", null);
            return Settlement.DEAD_LETTER;
        } catch (Throwable throwable) {
            return settleFailure(throwable, attempt, deliveryLog);
        }
    }

    private static Settlement settleFailure(Throwable failure, int attempt, DeliveryLog deliveryLog) {
        if (isInfrastructureFailure(failure)) {
            deliveryLog.retryLater(failure);
            return Settlement.RETRY_LATER;
        }
        if (attempt >= MAX_DELIVERIES) {
            deliveryLog.deadLettered("handler_failed", failure);
            return Settlement.DEAD_LETTER;
        }
        deliveryLog.retry(failure);
        return Settlement.REQUEUE;
    }

    private static boolean isInfrastructureFailure(Throwable failure) {
        return failure instanceof CannotCreateTransactionException
                || failure instanceof DataAccessResourceFailureException
                || failure instanceof TransientDataAccessException;
    }

    private static int deliveryAttempt(Message message) {
        return Stream.of(MessagingNames.DELIVERY_COUNT_HEADER, MessagingNames.ACQUIRED_COUNT_HEADER)
                .map(header -> message.getMessageProperties().getHeader(header))
                .filter(Number.class::isInstance)
                .map(count -> ((Number) count).intValue())
                .findFirst()
                .orElse(0) + 1;
    }
}
