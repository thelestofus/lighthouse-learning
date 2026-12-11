package com.lighthouse.learning.platform.logging;

import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.classic.spi.IThrowableProxy;
import ch.qos.logback.classic.spi.StackTraceElementProxy;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.slf4j.event.KeyValuePair;
import org.springframework.boot.json.JsonWriter;
import org.springframework.boot.logging.structured.StructuredLogFormatter;
import org.springframework.core.env.Environment;

public class StructuredJsonLogFormatter implements StructuredLogFormatter<ILoggingEvent> {

    private static final JsonWriter<Map<String, Object>> WRITER = JsonWriter.<Map<String, Object>>standard().withNewLineAtEnd();
    private static final int MAX_FRAMES = 30;
    private static final int MAX_CAUSES = 5;

    private final String service;
    private final String environment;

    public StructuredJsonLogFormatter(Environment environment) {
        this.service = environment.getProperty("spring.application.name", "unknown");
        this.environment = environment.getProperty("lighthouse.environment", "local");
    }

    @Override
    public String format(ILoggingEvent event) {
        Map<String, Object> fields = new LinkedHashMap<>();
        fields.put("timestamp", event.getInstant().toString());
        fields.put("level", event.getLevel().toString());
        fields.put("service", service);
        fields.put("environment", environment);
        fields.put("logger", event.getLoggerName());
        fields.put("message", LogRedaction.redact(event.getFormattedMessage()));
        event.getMDCPropertyMap().forEach((key, value) -> LogFields.copyAllowed(key, value, fields));
        List<KeyValuePair> pairs = event.getKeyValuePairs();
        if (pairs != null) {
            pairs.forEach(pair -> LogFields.copyAllowed(pair.key, pair.value, fields));
        }
        IThrowableProxy throwable = event.getThrowableProxy();
        if (throwable != null) {
            fields.putIfAbsent("errorClass", throwable.getClassName());
            fields.put("stackTrace", stackTraceWithoutMessages(throwable));
        }
        return WRITER.writeToString(fields);
    }

    private static String stackTraceWithoutMessages(IThrowableProxy throwable) {
        StringBuilder trace = new StringBuilder();
        IThrowableProxy current = throwable;
        for (int depth = 0; current != null && depth < MAX_CAUSES; depth++) {
            if (depth > 0) {
                trace.append("Caused by: ");
            }
            trace.append(current.getClassName()).append('\n');
            StackTraceElementProxy[] frames = current.getStackTraceElementProxyArray();
            for (int index = 0; index < Math.min(frames.length, MAX_FRAMES); index++) {
                trace.append("\tat ").append(frames[index].getStackTraceElement()).append('\n');
            }
            current = current.getCause();
        }
        return trace.toString();
    }
}
