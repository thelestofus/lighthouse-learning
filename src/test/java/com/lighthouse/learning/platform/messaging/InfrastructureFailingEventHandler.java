package com.lighthouse.learning.platform.messaging;

import java.util.concurrent.atomic.AtomicInteger;
import org.springframework.stereotype.Component;
import org.springframework.transaction.CannotCreateTransactionException;

@Component
public class InfrastructureFailingEventHandler implements EventHandler {

    public static final String EVENT_TYPE = "compliance.test.infrastructure";

    private final AtomicInteger calls = new AtomicInteger();
    private volatile int failures;

    @Override
    public String eventType() {
        return EVENT_TYPE;
    }

    @Override
    public void handle(EventEnvelope envelope) {
        if (calls.incrementAndGet() <= failures) {
            throw new CannotCreateTransactionException("Simulated database outage");
        }
    }

    public int calls() {
        return calls.get();
    }

    public void failFirst(int failures) {
        this.calls.set(0);
        this.failures = failures;
    }
}
