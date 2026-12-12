package com.lighthouse.learning.admin;

import com.lighthouse.learning.assistant.IntegrationsAdminClient;
import com.lighthouse.learning.assistant.PromptSection;
import com.lighthouse.learning.platform.security.CurrentUser;
import com.lighthouse.learning.platform.web.ApiException;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

@Service
@RequiredArgsConstructor
public class AiPrompts {

    static final List<String> KEYS = List.of("identity", "rules", "actions", "investigation", "catalog", "formatting",
            "follow-ups", "example");
    private static final int HISTORY = 20;
    private static final TypeReference<Map<String, String>> PARTS = new TypeReference<>() {
    };
    private static final String SELECT = "SELECT revision, parts, published_by, published_at FROM learning.ai_prompt "
            + "ORDER BY revision DESC LIMIT ?";

    private final JdbcClient jdbc;
    private final JsonMapper mapper;
    private final CurrentUser user;
    private final IntegrationsAdminClient integrations;

    public record Revision(int revision, Map<String, String> parts, String publishedBy, Instant publishedAt) {

        public Map<String, String> resolve(Map<String, String> overrides) {
            Map<String, String> resolved = new LinkedHashMap<>();
            KEYS.forEach(key -> resolved.put(key, overrides.containsKey(key) ? overrides.get(key) : parts.getOrDefault(key, "")));
            return Collections.unmodifiableMap(resolved);
        }
    }

    record Editor(List<PromptSection> sections, List<Revision> revisions) {
    }

    record SectionDefault(String key, String title, String condition, String defaultText) {
    }

    Editor editor() {
        return new Editor(integrations.promptSections(), history(HISTORY));
    }

    public Revision latest() {
        return history(1).getFirst();
    }

    List<SectionDefault> sectionDefaults() {
        List<PromptSection> sections = integrations.promptSections();
        Map<String, String> parts = latest().parts();
        return sections.stream()
                .map(section -> new SectionDefault(section.key(), section.title(), section.condition(), parts.get(section.key())))
                .toList();
    }

    Editor publish(int expected, Map<String, String> parts) {
        if (!parts.keySet().equals(Set.copyOf(KEYS))) {
            throw ApiException.badRequest("The base prompt must contain exactly the known sections.");
        }
        List<PromptSection> sections = integrations.promptSections();
        int inserted = jdbc.sql("""
                INSERT INTO learning.ai_prompt (revision, parts, published_by)
                SELECT revision + 1, CAST(? AS jsonb), ? FROM learning.ai_prompt WHERE revision = ?
                ON CONFLICT DO NOTHING
                """).params(mapper.writeValueAsString(ordered(parts)), user.require().username(), expected).update();
        if (inserted == 0) throw ApiException.conflict("Reload the published base prompt before saving.");
        return new Editor(sections, history(HISTORY));
    }

    private List<Revision> history(int limit) {
        return jdbc.sql(SELECT).params(limit).query((row, index) -> revision(row)).list();
    }

    private Revision revision(ResultSet row) throws SQLException {
        return new Revision(row.getInt("revision"), ordered(mapper.readValue(row.getString("parts"), PARTS)),
                row.getString("published_by"), row.getTimestamp("published_at").toInstant());
    }

    private static Map<String, String> ordered(Map<String, String> parts) {
        Map<String, String> ordered = new LinkedHashMap<>();
        KEYS.stream().filter(parts::containsKey).forEach(key -> ordered.put(key, parts.get(key)));
        return Collections.unmodifiableMap(ordered);
    }
}
