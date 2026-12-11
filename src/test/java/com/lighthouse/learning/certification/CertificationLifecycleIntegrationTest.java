package com.lighthouse.learning.certification;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

class CertificationLifecycleIntegrationTest extends AbstractCertificationIntegrationTest {

    @Autowired
    private CertificationExpiryService expiry;

    @Test
    void expiresOnlyValidatedCertificationsPastTheirDateAndPublishesEvents() {
        insertCertification("CERT-DUE", "VALIDATED", "2020-01-01");
        insertCertification("CERT-FUTURE", "VALIDATED", "2099-01-01");
        insertCertification("CERT-PENDING", "PENDING_VALIDATION", "2020-01-01");

        int expired = expiry.expireBatch();

        assertThat(expired).isEqualTo(1);
        assertThat(column("CERT-DUE", "state")).isEqualTo("EXPIRED");
        assertThat(column("CERT-FUTURE", "state")).isEqualTo("VALIDATED");
        assertThat(column("CERT-PENDING", "state")).isEqualTo("PENDING_VALIDATION");
        assertThat(outboxEvents("learning.certification.expired")).isEqualTo(1);
        assertThat(expiry.expireBatch()).isZero();
        assertThat(outboxEvents("learning.certification.expired")).isEqualTo(1);
    }

    @Test
    void replaysTheInitialLoadThroughTheDomainIdempotentlyAndWithoutNotifications() {
        List<Map<String, String>> rows = List.of(
                row("CERT-IMP-1", "employee@example.invalid", "Validated"),
                row("CERT-IMP-2", "employee@example.invalid", "Pending"),
                row("CERT-IMP-3", "nobody@example.invalid", "Validated"));

        importDataset("CERTIFICATIONS", true, rows);
        awaitEvents(1);

        assertThat(count("certification")).isEqualTo(2);
        assertThat(column("CERT-IMP-1", "state")).isEqualTo("VALIDATED");
        assertThat(column("CERT-IMP-2", "state")).isEqualTo("PENDING_VALIDATION");
        assertThat(outboxEvents("learning.certification.validated")).isEqualTo(1);
        assertThat(count("notification")).isZero();

        importDataset("CERTIFICATIONS", true, rows);
        awaitEvents(2);

        assertThat(count("certification")).isEqualTo(2);
        assertThat(outboxEvents("learning.certification.validated")).isEqualTo(1);
        assertThat(column("CERT-IMP-1", "version")).isEqualTo("1");
    }

    private void insertCertification(String id, String state, String expirationDate) {
        jdbc.update("""
                INSERT INTO learning.certification (certification_id, person_id, name, issuer, obtained_date, expiration_date,
                    role_relevant, paid, cost_eur, state, evidence_reference, created_at, updated_at, version)
                VALUES (?, ?, 'Synthetic', 'Example', '2019-01-01', ?::date, true, false, 0, ?, 'evidence://synthetic', now(), now(), 0)
                """, id, EMPLOYEE, expirationDate, state);
    }

    private static Map<String, String> row(String id, String email, String validationState) {
        return Map.of("CertificationID", id, "EmployeeEmail", email, "Name", "Synthetic Certificate", "Issuer", "Example Institute",
                "ObtainedDate", "2026-01-10", "ExpirationDate", "2099-12-31", "RoleRelevant", "True",
                "ValidationState", validationState, "EvidenceReference", "evidence://synthetic/" + id, "CostEUR", "0");
    }
}
