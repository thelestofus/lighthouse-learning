package com.lighthouse.learning.platform.messaging;

public interface EventHandler {

    String eventType();

    void handle(EventEnvelope envelope);
}
