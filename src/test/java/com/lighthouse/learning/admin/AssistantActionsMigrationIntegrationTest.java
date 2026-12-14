package com.lighthouse.learning.admin;

import static org.assertj.core.api.Assertions.assertThat;

import com.lighthouse.learning.support.AbstractMigrationIntegrationTest;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

class AssistantActionsMigrationIntegrationTest extends AbstractMigrationIntegrationTest {

    @Autowired
    private AiPolicies policies;

    @Test
    void defaultsToExactlyTheToolsAllowedForEachRoleWithoutChangingOtherSettings() {
        migrateTo("23");
        migrateToLatest();

        for (String role : List.of("employee", "manager", "training", "finance")) {
            assertThat(tools(role)).as(role).containsExactlyInAnyOrderElementsOf(policies.editor(role).tools());
        }
        assertThat(jdbc.queryForObject("""
                SELECT count(*) FROM migration_check.ai_role_policy p
                JOIN migration_check.ai_role_policy previous ON previous.role = p.role AND previous.revision = p.revision - 1
                WHERE p.revision = (SELECT max(revision) FROM migration_check.ai_role_policy WHERE role = p.role)
                  AND p.settings - 'tools' = previous.settings - 'tools'
                  AND p.published_by = 'system'
                """, Integer.class)).isEqualTo(4);
    }

    @Test
    void keepsTheDefaultActionLimitAndAllowsOnlyTheExplicitTeamReminderException() {
        migrateTo("28");
        migrateToLatest();
        assertThat(jdbc.queryForObject("SELECT parts ->> 'actions' FROM migration_check.ai_prompt ORDER BY revision DESC LIMIT 1",
                String.class)).contains("at most 10 items", "allOverduePeople", "Never use this for any subset");
    }

    @Test
    void preservesAdminPromptWhenAddingTeamReminders() {
        migrateTo("28");
        jdbc.update("""
                INSERT INTO migration_check.ai_prompt (revision, parts, published_by)
                SELECT revision + 1, parts, 'operator' FROM migration_check.ai_prompt ORDER BY revision DESC LIMIT 1
                """);
        migrateToLatest();
        assertThat(jdbc.queryForObject("SELECT published_by FROM migration_check.ai_prompt ORDER BY revision DESC LIMIT 1",
                String.class)).isEqualTo("operator");
    }

    @Test
    void preservesCustomTrainingPoliciesWhenAddingIfcamSync() {
        migrateTo("26");
        jdbc.update("""
                INSERT INTO migration_check.ai_role_policy (role, revision, settings, published_by)
                SELECT role, revision + 1, settings, 'operator'
                FROM migration_check.ai_role_policy WHERE role = 'training' ORDER BY revision DESC LIMIT 1
                """);
        migrateToLatest();
        assertThat(tools("training")).contains("create_path").doesNotContain("get_ifcam_sync", "run_ifcam_sync", "review_certification_files");
    }

    @Test
    void keepsAdminRestrictionsEvenWhenAFollowingMigrationPublishedTheLatestRevision() {
        migrateTo("19");
        jdbc.update("""
                INSERT INTO migration_check.ai_role_policy (role, revision, settings, published_by)
                SELECT role, revision + 1, settings, 'operator'
                FROM migration_check.ai_role_policy WHERE role = 'finance' AND revision = 0
                """);
        migrateToLatest();

        assertThat(tools("finance")).contains("build_chart", "build_report")
                .doesNotContain("decide_request", "mark_notifications_read");
        assertThat(tools("training")).contains("decide_request");
    }

    private List<String> tools(String role) {
        return jdbc.queryForList("""
                SELECT jsonb_array_elements_text(settings -> 'tools')
                FROM migration_check.ai_role_policy p WHERE role = ?
                  AND revision = (SELECT max(revision) FROM migration_check.ai_role_policy WHERE role = p.role)
                """, String.class, role);
    }
}
