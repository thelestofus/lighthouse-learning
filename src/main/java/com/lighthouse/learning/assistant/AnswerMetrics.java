package com.lighthouse.learning.assistant;

import tools.jackson.databind.JsonNode;

record AnswerMetrics(String mode, String tier, String model, String effort, Long inputTokens, Long cachedInputTokens,
        Long outputTokens, Long reasoningOutputTokens, Integer toolCalls, boolean refused) {

    private static final String DETERMINISTIC = "deterministic";

    static AnswerMetrics none(String policyModel) {
        return new AnswerMetrics(null, null, modelOf(policyModel), null, null, null, null, null, null, false);
    }

    static AnswerMetrics of(JsonNode answer, String policyModel) {
        String mode = text(answer.path("mode"));
        JsonNode route = answer.path("route");
        JsonNode usage = answer.path("usage");
        JsonNode toolCalls = answer.path("toolCalls");
        String model = route.isObject() ? text(route.path("model")) : DETERMINISTIC.equals(mode) ? null : modelOf(policyModel);
        return new AnswerMetrics(mode, text(route.path("tier")), model, text(route.path("effort")),
                count(usage.path("inputTokens")), count(usage.path("cachedInputTokens")), count(usage.path("outputTokens")),
                count(usage.path("reasoningOutputTokens")), toolCalls.isArray() ? toolCalls.size() : null,
                answer.path("refused").asBoolean(false));
    }

    private static String modelOf(String policyModel) {
        return DETERMINISTIC.equals(policyModel) || "auto".equals(policyModel) ? null : policyModel;
    }

    private static String text(JsonNode node) {
        return node.isString() ? node.asString() : null;
    }

    private static Long count(JsonNode node) {
        return node.isIntegralNumber() && node.asLong() >= 0 ? node.asLong() : null;
    }
}
