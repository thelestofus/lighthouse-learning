package com.lighthouse.learning.platform.logging;

import static org.assertj.core.api.Assertions.assertThat;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.spi.LoggingEvent;
import com.jayway.jsonpath.JsonPath;
import java.time.Instant;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.slf4j.event.KeyValuePair;
import org.springframework.mock.env.MockEnvironment;

class StructuredJsonLogFormatterTest {

    @Test
    void formatsOneRedactedJsonLine() {
        MockEnvironment environment = new MockEnvironment()
                .withProperty("spring.application.name", "learning")
                .withProperty("lighthouse.environment", "test");
        LoggingEvent event = new LoggingEvent();
        event.setLevel(Level.INFO);
        event.setLoggerName("test.logger");
        event.setTimeStamp(Instant.parse("2026-10-23T08:18:00Z").toEpochMilli());
        event.setMessage("login Bearer eyJhbGciOiJIUzI1NiJ9.eyJzdWIiOiJ4In0.c2lnbmF0dXJl for sentinel.user@example.invalid password=SentinelPass123");
        event.setMDCPropertyMap(Map.of("correlationId", "corr-12345678", "password", "SentinelPass123"));
        event.addKeyValuePair(new KeyValuePair("operation", "test.op"));
        event.addKeyValuePair(new KeyValuePair("email", "sentinel.user@example.invalid"));

        String json = new StructuredJsonLogFormatter(environment).format(event);

        assertThat(JsonPath.<String>read(json, "$.service")).isEqualTo("learning");
        assertThat(JsonPath.<String>read(json, "$.environment")).isEqualTo("test");
        assertThat(JsonPath.<String>read(json, "$.timestamp")).isEqualTo("2026-10-23T08:18:00Z").endsWith("Z");
        assertThat(JsonPath.<String>read(json, "$.correlationId")).isEqualTo("corr-12345678");
        assertThat(JsonPath.<String>read(json, "$.operation")).isEqualTo("test.op");
        assertThat(JsonPath.<String>read(json, "$.level")).isEqualTo("INFO");
        assertThat(json)
                .doesNotContain("SentinelPass123")
                .doesNotContain("sentinel.user@example.invalid")
                .doesNotContain("eyJhbGciOiJIUzI1NiJ9");
    }
}
