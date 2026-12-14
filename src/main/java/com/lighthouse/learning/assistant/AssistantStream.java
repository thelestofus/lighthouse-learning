package com.lighthouse.learning.assistant;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.function.Function;
import org.springframework.http.HttpStatus;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

final class AssistantStream {

    enum End {
        ANSWERED,
        CANCELLED,
        FAILED,
        INCOMPLETE
    }

    @FunctionalInterface
    interface LineSink {
        void send(String line) throws IOException;
    }

    private static final String TYPE = "type";
    private static final int CHUNK_BYTES = 8192;

    private final JsonMapper mapper;
    private final LineSink sink;

    AssistantStream(JsonMapper mapper, LineSink sink) {
        this.mapper = mapper;
        this.sink = sink;
    }

    End relay(InputStream body, Function<ObjectNode, JsonNode> onAnswer) throws IOException {
        ByteArrayOutputStream line = new ByteArrayOutputStream();
        byte[] chunk = new byte[CHUNK_BYTES];
        int read;
        while ((read = body.read(chunk)) != -1) {
            for (int index = 0; index < read; index++) {
                if (chunk[index] != '\n') {
                    line.write(chunk[index]);
                    continue;
                }
                End end = complete(line, onAnswer);
                if (end != End.INCOMPLETE) {
                    return end;
                }
            }
        }
        return complete(line, onAnswer);
    }

    void error(int status) throws IOException {
        ObjectNode event = mapper.createObjectNode();
        event.put(TYPE, "error");
        event.put("status", status);
        write(event);
    }

    private End complete(ByteArrayOutputStream line, Function<ObjectNode, JsonNode> onAnswer) throws IOException {
        String text = line.toString(StandardCharsets.UTF_8);
        line.reset();
        return text.isBlank() ? End.INCOMPLETE : handle(mapper.readTree(text), onAnswer);
    }

    private End handle(JsonNode event, Function<ObjectNode, JsonNode> onAnswer) throws IOException {
        String type = event.path(TYPE).asString("");
        if ("cancelled".equals(type)) {
            return End.CANCELLED;
        }
        if ("progress".equals(type)) {
            write(progress(event));
            return End.INCOMPLETE;
        }
        if (("delta".equals(type) || "speech".equals(type)) && event.path("text").isString()) {
            ObjectNode delta = mapper.createObjectNode();
            delta.put(TYPE, type);
            delta.put("text", event.path("text").asString());
            if ("delta".equals(type) && event.path("charts").isArray()) {
                delta.set("charts", event.get("charts"));
            }
            write(delta);
            return End.INCOMPLETE;
        }
        if ("answer".equals(type) && event instanceof ObjectNode answer) {
            answer.remove(TYPE);
            ObjectNode stored = mapper.createObjectNode();
            stored.put(TYPE, "answer");
            stored.setAll((ObjectNode) onAnswer.apply(answer));
            write(stored);
            return End.ANSWERED;
        }
        if ("error".equals(type)) {
            error(clientStatus(event.path("status").asInt(HttpStatus.SERVICE_UNAVAILABLE.value())));
            return End.FAILED;
        }
        return End.INCOMPLETE;
    }

    private ObjectNode progress(JsonNode event) {
        ObjectNode progress = mapper.createObjectNode();
        progress.put(TYPE, "progress");
        progress.put("activity", event.path("activity").asString("other"));
        progress.put("outcome", event.path("outcome").asString("failed"));
        progress.put("elapsedMs", event.path("elapsedMs").asLong(0));
        return progress;
    }

    private void write(JsonNode event) throws IOException {
        sink.send(mapper.writeValueAsString(event) + "\n");
    }

    static int clientStatus(int status) {
        return status == HttpStatus.GATEWAY_TIMEOUT.value() ? status : HttpStatus.SERVICE_UNAVAILABLE.value();
    }
}
