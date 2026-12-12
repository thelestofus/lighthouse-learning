package com.lighthouse.learning.support;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;

public abstract class AbstractMigrationIntegrationTest extends AbstractIntegrationTest {

    protected static final String SCHEMA = "migration_check";

    @BeforeEach
    @AfterEach
    void dropScratchSchema() {
        jdbc.execute("DROP SCHEMA IF EXISTS " + SCHEMA + " CASCADE");
    }

    protected void migrateTo(String version) {
        Flyway.configure()
                .dataSource(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword())
                .schemas(SCHEMA)
                .defaultSchema(SCHEMA)
                .createSchemas(true)
                .locations("classpath:db/migration/postgresql")
                .target(version)
                .load()
                .migrate();
    }

    protected void migrateToLatest() {
        migrateTo("latest");
    }
}
