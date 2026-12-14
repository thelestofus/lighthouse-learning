package com.lighthouse.learning.admin;

import com.lighthouse.learning.platform.security.CurrentUser;
import com.lighthouse.learning.platform.web.ApiException;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import tools.jackson.databind.json.JsonMapper;

@Service
public class AiPolicies {

    private static final List<String> READ_TOOLS = List.of("list_views", "describe_view", "run_sql", "build_chart", "build_report",
            "get_evidence");
    private static final Map<String, List<String>> ROLE_READ_TOOLS = Map.of(
            "manager", List.of("list_learning_paths"),
            "training", List.of("get_person_kpis", "list_learning_paths", "get_ifcam_sync", "review_certification_files"));
    private static final Map<String, List<String>> ACTION_TOOLS = Map.of(
            "employee", List.of("accept_recommendations", "enrol_course", "request_training", "register_certification",
                    "mark_notifications_read"),
            "manager", List.of("decide_request", "accept_recommendations", "enrol_course", "send_reminder", "assign_course", "assign_path",
                    "request_training", "register_certification", "mark_notifications_read"),
            "training", List.of("decide_request", "decide_certification", "accept_recommendations", "enrol_course",
                    "assign_course", "assign_path", "create_path", "request_training", "register_certification", "mark_notifications_read", "create_course",
                    "update_course", "deactivate_course", "update_notification_settings", "set_approvers", "run_ifcam_sync"),
            "finance", List.of("decide_request", "mark_notifications_read"));
    private static final Map<String, List<String>> SKILLS = Map.of(
            "employee", List.of("ACCEPT_RECOMMENDATIONS"),
            "manager", List.of("REMINDER", "REQUEST_DECISIONS"),
            "training", List.of("CERTIFICATION_REVIEW", "REQUEST_DECISIONS"),
            "finance", List.of("PAID_REQUEST_REVIEW", "REQUEST_DECISIONS"));

    private final JdbcClient jdbc;
    private final JsonMapper mapper;
    private final CurrentUser user;
    private final List<String> models;

    AiPolicies(JdbcClient jdbc, JsonMapper mapper, CurrentUser user, @Value("${lighthouse.ai.models:default}") String models) {
        this.jdbc = jdbc;
        this.mapper = mapper;
        this.user = user;
        this.models = Arrays.stream(("default,deterministic,auto," + models).split(",")).map(String::trim).filter(s -> !s.isEmpty()).distinct().toList();
    }

    public record Revision(int revision, AiPolicy policy, String publishedBy, Instant publishedAt) {
    }

    record Editor(List<Revision> revisions, List<String> models, List<String> tools, List<String> skills) {
    }

    Editor editor(String role) {
        return new Editor(history(role, 20), models, toolsOf(role), SKILLS.get(role));
    }

    public Revision forInvestigation() {
        Revision current = history(user.require().role().claimValue(), 1).getFirst();
        if (!current.policy().enabled() || !models.contains(current.policy().model())) {
            throw new AccessDeniedException("The assistant is disabled for this profile.");
        }
        return current;
    }

    private List<Revision> history(String role, int limit) {
        requireRole(role);
        return jdbc.sql("""
                SELECT revision, settings, published_by, published_at FROM learning.ai_role_policy
                WHERE role = ? ORDER BY revision DESC LIMIT ?
                """).params(role, limit).query((row, index) -> new Revision(row.getInt("revision"),
                        mapper.readValue(row.getString("settings"), AiPolicy.class), row.getString("published_by"),
                        row.getTimestamp("published_at").toInstant())).list();
    }

    Editor publish(String role, int expected, AiPolicy policy) {
        requireRole(role);
        if (!models.contains(policy.model()) || !toolsOf(role).containsAll(policy.tools()) || !SKILLS.get(role).containsAll(policy.skills())) {
            throw ApiException.badRequest("Unknown model, skill or MCP tool for this role.");
        }
        if (!AiPrompts.KEYS.containsAll(policy.sections().keySet())) {
            throw ApiException.badRequest("Unknown prompt section.");
        }
        int inserted = jdbc.sql("""
                INSERT INTO learning.ai_role_policy (role, revision, settings, published_by)
                SELECT ?, revision + 1, CAST(? AS jsonb), ? FROM learning.ai_role_policy
                WHERE role = ? AND revision = ?
                ON CONFLICT DO NOTHING
                """).params(role, mapper.writeValueAsString(policy), user.require().username(), role, expected).update();
        if (inserted == 0) throw ApiException.conflict("Reload the published policy before saving.");
        return editor(role);
    }

    private static List<String> toolsOf(String role) {
        return Stream.of(READ_TOOLS, ROLE_READ_TOOLS.getOrDefault(role, List.of()), ACTION_TOOLS.get(role))
                .flatMap(List::stream).toList();
    }

    private static void requireRole(String role) {
        if (!SKILLS.containsKey(role)) throw ApiException.badRequest("Unknown business role.");
    }
}
