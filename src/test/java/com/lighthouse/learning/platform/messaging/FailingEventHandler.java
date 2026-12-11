package com.lighthouse.learning.platform.messaging;

import java.util.concurrent.atomic.AtomicInteger;
import org.springframework.stereotype.Component;

@Component
public class FailingEventHandler implements EventHandler {

    public static final String EVENT_TYPE = "compliance.test.failing";

    private final AtomicInteger calls = new AtomicInteger();

    @Override
    public String eventType() {
        return EVENT_TYPE;
    }

    @Override
    public void handle(EventEnvelope envelope) {
        calls.incrementAndGet();
        throw new IllegalStateException("Simulated transient failure");
    }

    public int calls() {
        return calls.get();
    }

    public void reset() {
        calls.set(0);
    }
}
