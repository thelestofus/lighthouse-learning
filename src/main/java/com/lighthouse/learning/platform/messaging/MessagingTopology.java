package com.lighthouse.learning.platform.messaging;

import java.time.Duration;
import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.ExchangeBuilder;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class MessagingTopology {

    @Bean
    TopicExchange eventsExchange() {
        return ExchangeBuilder.topicExchange(MessagingNames.EVENTS_EXCHANGE).durable(true).build();
    }

    @Bean
    DirectExchange deadLetterExchange() {
        return ExchangeBuilder.directExchange(MessagingNames.DEAD_LETTER_EXCHANGE).durable(true).build();
    }

    @Bean
    Queue complianceEventsQueue() {
        return QueueBuilder.durable(MessagingNames.COMPLIANCE_EVENTS_QUEUE)
                .quorum()
                .deadLetterExchange(MessagingNames.DEAD_LETTER_EXCHANGE)
                .deadLetterRoutingKey(MessagingNames.COMPLIANCE_EVENTS_DEAD_LETTER_QUEUE)
                .build();
    }

    @Bean
    Queue complianceEventsDeadLetterQueue() {
        return QueueBuilder.durable(MessagingNames.COMPLIANCE_EVENTS_DEAD_LETTER_QUEUE).quorum().build();
    }

    @Bean
    Queue complianceEventsRetryQueue(@Value("${lighthouse.messaging.retry-delay:10s}") Duration retryDelay) {
        return QueueBuilder.durable(MessagingNames.COMPLIANCE_EVENTS_RETRY_QUEUE)
                .quorum()
                .ttl((int) retryDelay.toMillis())
                .deadLetterExchange("")
                .deadLetterRoutingKey(MessagingNames.COMPLIANCE_EVENTS_QUEUE)
                .build();
    }

    @Bean
    Binding complianceEventsBinding() {
        return BindingBuilder.bind(complianceEventsQueue()).to(eventsExchange()).with(MessagingNames.COMPLIANCE_EVENTS_BINDING);
    }

    @Bean
    Binding complianceEventsDeadLetterBinding() {
        return BindingBuilder.bind(complianceEventsDeadLetterQueue()).to(deadLetterExchange())
                .with(MessagingNames.COMPLIANCE_EVENTS_DEAD_LETTER_QUEUE);
    }
}
