package com.lighthouse.learning.platform.logging;

import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.spi.LoggingEventBuilder;

public final class OperationLog {

    private final Logger log;
    private final String operation;
    private final long startedNanos = System.nanoTime();

    private OperationLog(Logger log, String operation) {
        this.log = log;
        this.operation = operation;
    }

    public static OperationLog start(Logger log, String operation) {
        return new OperationLog(log, operation);
    }

    public String name() {
        return operation;
    }

    public void success(Map<String, Object> fields) {
        write("success", fields);
    }

    public void write(String outcome, Map<String, Object> fields) {
        LoggingEventBuilder event = log.atInfo()
                .addKeyValue("operation", operation)
                .addKeyValue("outcome", outcome)
                .addKeyValue("durationMs", (System.nanoTime() - startedNanos) / 1_000_000);
        fields.forEach(event::addKeyValue);
        event.log(operation);
    }
}
