package com.lighthouse.learning.admin;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
class AiFeedbackReport {

    private static final int ITEMS = 20;
    private static final int ANSWER_PREVIEW = 300;
    private static final String FAILED = "u.outcome IN ('failed', 'refused')";
    private static final String WINDOW = "u.asked_at >= :from AND u.asked_at < :to AND u.outcome <> 'rate_limited'";

    private final JdbcClient jdbc;

    record Totals(long answered, long up, long down, long failed) {
    }

    record Version(String role, Integer promptRevision, Integer policyRevision, long answered, long up, long down, long failed) {
    }

    record Item(Instant askedAt, String role, String tier, String model, Integer promptRevision, Integer policyRevision,
            String outcome, String verdict, String reason, String questionPreview, String answerPreview) {
    }

    record Report(LocalDate from, LocalDate to, Totals totals, List<Version> byVersion, List<Item> items) {
    }

    @Transactional(readOnly = true)
    Report get(LocalDate from, LocalDate to) {
        UtcRange range = UtcRange.of(from, to);
        List<Version> versions = versions(range);
        Totals totals = new Totals(versions.stream().mapToLong(Version::answered).sum(), versions.stream().mapToLong(Version::up).sum(),
                versions.stream().mapToLong(Version::down).sum(), versions.stream().mapToLong(Version::failed).sum());
        return new Report(from, to, totals, versions, items(range));
    }

    private List<Version> versions(UtcRange range) {
        return jdbc.sql("""
                SELECT u.role, u.prompt_revision, u.policy_revision,
                    count(*) FILTER (WHERE u.outcome = 'answered') AS answered,
                    count(*) FILTER (WHERE u.verdict = 'up') AS up,
                    count(*) FILTER (WHERE u.verdict = 'down') AS down,
                    count(*) FILTER (WHERE %s) AS failed
                FROM learning.assistant_usage u
                WHERE %s
                GROUP BY u.role, u.prompt_revision, u.policy_revision
                ORDER BY u.role, u.prompt_revision DESC NULLS LAST, u.policy_revision DESC NULLS LAST
                """.formatted(FAILED, WINDOW))
                .param("from", range.start()).param("to", range.end())
                .query((row, index) -> new Version(row.getString("role"), nullableInt(row, "prompt_revision"),
                        nullableInt(row, "policy_revision"), row.getLong("answered"), row.getLong("up"), row.getLong("down"),
                        row.getLong("failed")))
                .list();
    }

    private List<Item> items(UtcRange range) {
        return jdbc.sql("""
                SELECT u.asked_at, u.role, u.tier, u.model, u.prompt_revision, u.policy_revision, u.outcome, u.verdict,
                    u.verdict_reason, u.question_preview, left(CAST(t.answer AS jsonb) ->> 'answer', :preview) AS answer_preview
                FROM learning.assistant_usage u LEFT JOIN learning.assistant_turn t ON t.id = u.turn_id
                WHERE %s AND (u.verdict = 'down' OR %s)
                ORDER BY u.asked_at DESC, u.id
                LIMIT :limit
                """.formatted(WINDOW, FAILED))
                .param("from", range.start()).param("to", range.end()).param("preview", ANSWER_PREVIEW).param("limit", ITEMS)
                .query((row, index) -> new Item(row.getTimestamp("asked_at").toInstant(), row.getString("role"),
                        row.getString("tier"), row.getString("model"), nullableInt(row, "prompt_revision"),
                        nullableInt(row, "policy_revision"), row.getString("outcome"), row.getString("verdict"),
                        row.getString("verdict_reason"), row.getString("question_preview"), row.getString("answer_preview")))
                .list();
    }

    private static Integer nullableInt(ResultSet row, String column) throws SQLException {
        int value = row.getInt(column);
        return row.wasNull() ? null : value;
    }
}
