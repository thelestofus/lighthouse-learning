package com.lighthouse.learning.certification;

import static org.assertj.core.api.Assertions.assertThat;

import com.lighthouse.learning.support.AbstractMigrationIntegrationTest;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

class ValidatedOnMigrationIntegrationTest extends AbstractMigrationIntegrationTest {

    private static final UUID OWNER = UUID.fromString("00000000-0000-0000-0000-0000000000e1");
    private static final UUID DECIDER = UUID.fromString("00000000-0000-0000-0000-0000000000b2");

    @Autowired
    private JsonMapper mapper;

    @Test
    void backfillsTheValidationDateAndPublishesItForTheProjection() {
        migrateTo("14");
        jdbc.update("INSERT INTO migration_check.person_directory VALUES (?, 'owner@example.invalid', 'Owner', true, NULL, NULL, NULL, "
                + "gen_random_uuid(), now())", OWNER);
        insertCertification("CERT-OLD", "EXPIRED", DECIDER, "2026-03-01 12:00:00+00", null);
        insertCertification("CERT-NEW", "VALIDATED", DECIDER, "2026-03-05 23:30:00-05", "CERT-OLD");
        insertCertification("CERT-PENDING", "PENDING_VALIDATION", null, null, null);
        insertCertification("CERT-IMPORTED", "VALIDATED", null, null, null);

        migrateToLatest();

        assertThat(validatedOn("CERT-OLD")).isEqualTo("2026-03-01");
        assertThat(validatedOn("CERT-NEW")).isEqualTo("2026-03-06");
        assertThat(validatedOn("CERT-PENDING")).isNull();
        assertThat(validatedOn("CERT-IMPORTED")).isNull();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM migration_check.outbox_event", Integer.class)).isEqualTo(2);
        assertThat(eventType("CERT-OLD")).isEqualTo("learning.certification.expired");
        assertThat(eventType("CERT-NEW")).isEqualTo("learning.certification.validated");
        assertThat(jdbc.queryForObject("SELECT count(*) FROM migration_check.outbox_event WHERE sent_at IS NULL AND attempts = 0 "
                + "AND correlation_id ~ '^[A-Za-z0-9._-]{8,64}$'", Integer.class)).isEqualTo(2);
    }

    @Test
    void producesTheSamePayloadShapeAsTheWorkflow() {
        migrateTo("14");
        jdbc.update("INSERT INTO migration_check.person_directory VALUES (?, 'owner@example.invalid', 'Owner', true, NULL, NULL, NULL, "
                + "gen_random_uuid(), now())", OWNER);
        insertCertification("CERT-OLD", "EXPIRED", DECIDER, "2026-03-01 12:00:00+00", null);
        insertCertification("CERT-NEW", "VALIDATED", DECIDER, "2026-03-05 23:30:00-05", "CERT-OLD");

        migrateToLatest();

        String stored = payload("CERT-NEW");
        CertificationEventPayload expected = new CertificationEventPayload("CERT-NEW", OWNER, "owner@example.invalid", "Certificate",
                "Issuer", LocalDate.parse("2026-01-10"), LocalDate.parse("2027-12-31"), true, CertificationState.VALIDATED, "CERT-OLD",
                LocalDate.parse("2026-03-06"));
        assertThat(mapper.readValue(stored, CertificationEventPayload.class)).isEqualTo(expected);
        assertThat(fieldNames(mapper.readTree(stored))).isEqualTo(fieldNames(mapper.valueToTree(expected)));
        assertThat(mapper.readTree(stored).get("validationState").asString()).isEqualTo("VALIDATED");
    }

    @Test
    void publishesAnAbsentEmailKeyAsNull() {
        migrateTo("14");
        insertCertification("CERT-NEW", "VALIDATED", DECIDER, "2026-03-05 12:00:00+00", null);

        migrateToLatest();

        assertThat(mapper.readValue(payload("CERT-NEW"), CertificationEventPayload.class).emailKey()).isNull();
    }

    private void insertCertification(String id, String state, UUID decidedBy, String decidedAt, String renews) {
        jdbc.update("INSERT INTO migration_check.certification (certification_id, person_id, name, issuer, obtained_date, "
                + "expiration_date, role_relevant, paid, cost_eur, state, evidence_reference, renews_certification_id, "
                + "decided_by_person_id, decided_at, created_at, updated_at, version) VALUES (?, ?, 'Certificate', 'Issuer', "
                + "'2026-01-10', '2027-12-31', true, false, 0, ?, 'evidence://synthetic/1', ?, ?, ?::timestamptz, now(), now(), 0)",
                id, OWNER, state, renews, decidedBy, decidedAt);
    }

    private String validatedOn(String id) {
        return jdbc.queryForObject("SELECT validated_on::text FROM migration_check.certification WHERE certification_id = ?",
                String.class, id);
    }

    private String eventType(String id) {
        return jdbc.queryForObject("SELECT event_type FROM migration_check.outbox_event WHERE payload::jsonb ->> 'certificationId' = ?",
                String.class, id);
    }

    private String payload(String id) {
        return jdbc.queryForObject("SELECT payload FROM migration_check.outbox_event WHERE payload::jsonb ->> 'certificationId' = ?",
                String.class, id);
    }

    private static List<String> fieldNames(JsonNode node) {
        return node.propertyNames().stream().sorted().toList();
    }
}
