package com.lighthouse.learning.admin;

import static org.assertj.core.api.Assertions.assertThat;

import com.lighthouse.learning.support.AbstractMigrationIntegrationTest;
import org.junit.jupiter.api.Test;

class RockyIdentityMigrationIntegrationTest extends AbstractMigrationIntegrationTest {

    @Test
    void namesTheAssistantRockyInTheSeededPrompt() {
        migrateTo("20");
        assertThat(identity(1)).startsWith("You are the Lighthouse investigation assistant, a training compliance analyst.");

        migrateToLatest();

        assertThat(identity(1)).startsWith("You are Rocky, the Lighthouse investigation assistant, a training compliance analyst.")
                .contains("\n\nThe person asking has the role {{role}}.")
                .doesNotContain("You are the Lighthouse investigation assistant");
    }

    @Test
    void keepsThePromptWhenAnAdminAlreadyPublishedARevision() {
        migrateTo("20");
        String original = identity(1);
        jdbc.update("INSERT INTO " + SCHEMA + ".ai_prompt (revision, parts, published_by) "
                + "SELECT 2, parts, 'operator' FROM " + SCHEMA + ".ai_prompt WHERE revision = 1");

        migrateToLatest();

        assertThat(identity(1)).isEqualTo(original);
        assertThat(identity(2)).isEqualTo(original);
    }

    private String identity(int revision) {
        return jdbc.queryForObject("SELECT parts ->> 'identity' FROM " + SCHEMA + ".ai_prompt WHERE revision = ?", String.class, revision);
    }
}
