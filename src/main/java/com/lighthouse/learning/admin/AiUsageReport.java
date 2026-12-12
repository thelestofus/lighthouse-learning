package com.lighthouse.learning.admin;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Stream;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

@Service
@RequiredArgsConstructor
class AiUsageReport {

    private static final int TOP_QUESTIONS = 10;
    private static final int COST_SCALE = 6;
    private static final int RATE_SCALE = 4;
    private static final String SCOPE = """
            WITH price AS (
                SELECT * FROM jsonb_to_recordset(CAST(:prices AS jsonb)) AS p(model text, input numeric, cached numeric, output numeric)
            ), scoped AS (
                SELECT u.*, CASE
                    WHEN coalesce(u.input_tokens, 0) + coalesce(u.output_tokens, 0) = 0 THEN 0
                    WHEN price.model IS NULL THEN NULL
                    ELSE (greatest(coalesce(u.input_tokens, 0) - coalesce(u.cached_input_tokens, 0), 0) * price.input
                        + coalesce(u.cached_input_tokens, 0) * price.cached
                        + coalesce(u.output_tokens, 0) * price.output) / 1000000
                END AS cost
                FROM learning.assistant_usage u LEFT JOIN price ON price.model = u.model
                WHERE u.asked_at >= :from AND u.asked_at < :to
            )
            """;

    private final JdbcClient jdbc;
    private final JsonMapper mapper;
    private final AiPrices prices;

    record Totals(long questions, long inputTokens, long cachedInputTokens, long outputTokens, long reasoningOutputTokens,
            BigDecimal costUsd, Long medianDurationMs, Long p95DurationMs, BigDecimal cacheHitRate) {
    }

    record Group(String key, long questions, long inputTokens, long cachedInputTokens, long outputTokens,
            long reasoningOutputTokens, BigDecimal costUsd) {
    }

    record Day(LocalDate date, long questions, long inputTokens, long outputTokens, BigDecimal costUsd) {
    }

    record TopQuestion(Instant askedAt, String role, String tier, String model, String questionPreview, Long inputTokens,
            Long outputTokens, BigDecimal costUsd) {
    }

    record Report(LocalDate from, LocalDate to, List<String> pricesConfigured, Totals totals, List<Group> byModel,
            List<Group> byTier, List<Group> byRole, List<Day> daily, List<TopQuestion> topQuestions) {
    }

    private record Slice(LocalDate date, String role, String tier, String model, long questions, long inputTokens,
            long cachedInputTokens, long outputTokens, long reasoningOutputTokens, BigDecimal cost, boolean unpriced) {
    }

    private record Durations(Long median, Long p95) {
    }

    @Transactional(readOnly = true)
    Report get(LocalDate from, LocalDate to) {
        UtcRange range = UtcRange.of(from, to);
        Map<String, Object> scope = Map.of("prices", mapper.writeValueAsString(prices.all()), "from", range.start(),
                "to", range.end());
        List<Slice> slices = slices(scope);
        Durations durations = durations(scope);
        Tally total = tally(slices.stream());
        Totals totals = new Totals(total.questions, total.inputTokens, total.cachedInputTokens, total.outputTokens,
                total.reasoningOutputTokens, total.cost(), durations.median(), durations.p95(), total.cacheHitRate());
        return new Report(from, to, prices.models(), totals, groups(slices, Slice::model), groups(slices, Slice::tier),
                groups(slices, Slice::role), daily(slices, from, to), top(scope));
    }

    private List<Slice> slices(Map<String, Object> scope) {
        return jdbc.sql(SCOPE + """
                SELECT (asked_at AT TIME ZONE 'UTC')::date AS day, role, tier, model, count(*) AS questions,
                    coalesce(sum(input_tokens), 0) AS input_tokens, coalesce(sum(cached_input_tokens), 0) AS cached_input_tokens,
                    coalesce(sum(output_tokens), 0) AS output_tokens,
                    coalesce(sum(reasoning_output_tokens), 0) AS reasoning_output_tokens,
                    coalesce(sum(cost), 0) AS cost, bool_or(cost IS NULL) AS unpriced
                FROM scoped GROUP BY 1, 2, 3, 4
                """).params(scope).query((row, index) -> new Slice(row.getObject("day", LocalDate.class), row.getString("role"),
                        row.getString("tier"), row.getString("model"), row.getLong("questions"), row.getLong("input_tokens"),
                        row.getLong("cached_input_tokens"), row.getLong("output_tokens"), row.getLong("reasoning_output_tokens"),
                        row.getBigDecimal("cost"), row.getBoolean("unpriced"))).list();
    }

    private Durations durations(Map<String, Object> scope) {
        return jdbc.sql(SCOPE + """
                SELECT round(percentile_cont(0.5) WITHIN GROUP (ORDER BY duration_ms))::bigint AS median,
                    round(percentile_cont(0.95) WITHIN GROUP (ORDER BY duration_ms))::bigint AS p95
                FROM scoped WHERE outcome = 'answered' AND duration_ms IS NOT NULL
                """).params(scope).query((row, index) -> new Durations(nullableLong(row, "median"), nullableLong(row, "p95")))
                .single();
    }

    private List<TopQuestion> top(Map<String, Object> scope) {
        return jdbc.sql(SCOPE + """
                SELECT asked_at, role, tier, model, question_preview, input_tokens, output_tokens, cost FROM scoped
                ORDER BY cost DESC NULLS LAST, coalesce(input_tokens, 0) + coalesce(output_tokens, 0) DESC, asked_at DESC, id
                LIMIT :limit
                """).params(scope).param("limit", TOP_QUESTIONS).query((row, index) -> new TopQuestion(
                        row.getTimestamp("asked_at").toInstant(), row.getString("role"), row.getString("tier"),
                        row.getString("model"), row.getString("question_preview"), nullableLong(row, "input_tokens"),
                        nullableLong(row, "output_tokens"), money(row.getBigDecimal("cost")))).list();
    }

    private static List<Group> groups(List<Slice> slices, Function<Slice, String> key) {
        Map<String, List<Slice>> grouped = new LinkedHashMap<>();
        slices.forEach(slice -> grouped.computeIfAbsent(key.apply(slice), ignored -> new ArrayList<>()).add(slice));
        return grouped.entrySet().stream().map(entry -> {
            Tally tally = tally(entry.getValue().stream());
            return new Group(entry.getKey(), tally.questions, tally.inputTokens, tally.cachedInputTokens, tally.outputTokens,
                    tally.reasoningOutputTokens, tally.cost());
        }).sorted(Comparator.comparingLong(Group::questions).reversed()
                .thenComparing(Group::key, Comparator.nullsLast(Comparator.naturalOrder()))).toList();
    }

    private static List<Day> daily(List<Slice> slices, LocalDate from, LocalDate to) {
        return from.datesUntil(to.plusDays(1)).map(date -> {
            Tally tally = tally(slices.stream().filter(slice -> slice.date().equals(date)));
            return new Day(date, tally.questions, tally.inputTokens, tally.outputTokens, tally.cost());
        }).toList();
    }

    private static Tally tally(Stream<Slice> slices) {
        Tally tally = new Tally();
        slices.forEach(tally::add);
        return tally;
    }

    private static Long nullableLong(ResultSet row, String column) throws SQLException {
        long value = row.getLong(column);
        return row.wasNull() ? null : value;
    }

    private static BigDecimal money(BigDecimal value) {
        return value == null ? null : value.setScale(COST_SCALE, RoundingMode.HALF_UP);
    }

    private static final class Tally {
        private long questions;
        private long inputTokens;
        private long cachedInputTokens;
        private long outputTokens;
        private long reasoningOutputTokens;
        private BigDecimal cost = BigDecimal.ZERO;
        private boolean unpriced;

        void add(Slice slice) {
            questions += slice.questions();
            inputTokens += slice.inputTokens();
            cachedInputTokens += slice.cachedInputTokens();
            outputTokens += slice.outputTokens();
            reasoningOutputTokens += slice.reasoningOutputTokens();
            cost = cost.add(Objects.requireNonNullElse(slice.cost(), BigDecimal.ZERO));
            unpriced = unpriced || slice.unpriced();
        }

        BigDecimal cost() {
            return unpriced ? null : money(cost);
        }

        BigDecimal cacheHitRate() {
            if (inputTokens == 0) return null;
            return BigDecimal.valueOf(cachedInputTokens).divide(BigDecimal.valueOf(inputTokens), RATE_SCALE, RoundingMode.HALF_UP);
        }
    }
}
