package com.lighthouse.learning.platform.messaging;

public final class MessagingNames {

    public static final String PRODUCER = "learning";
    public static final String EVENTS_EXCHANGE = "lighthouse.events";
    public static final String DEAD_LETTER_EXCHANGE = "lighthouse.dlx";
    public static final String COMPLIANCE_EVENTS_QUEUE = "learning.compliance-events";
    public static final String COMPLIANCE_EVENTS_DEAD_LETTER_QUEUE = "learning.compliance-events.dlq";
    public static final String COMPLIANCE_EVENTS_RETRY_QUEUE = "learning.compliance-events.retry";
    public static final String COMPLIANCE_EVENTS_BINDING = "compliance.#";
    public static final String CORRELATION_HEADER = "x-correlation-id";
    public static final String DELIVERY_COUNT_HEADER = "x-delivery-count";
    public static final String ACQUIRED_COUNT_HEADER = "x-acquired-count";
    public static final int SCHEMA_VERSION = 1;

    private MessagingNames() {
    }
}
