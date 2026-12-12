package com.lighthouse.learning.certification;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Table(name = "certification")
public class Certification {

    @Id
    @Column(name = "certification_id")
    private String certificationId;

    @Column(name = "person_id")
    private UUID personId;

    private String name;

    private String issuer;

    @Column(name = "obtained_date")
    private LocalDate obtainedDate;

    @Column(name = "expiration_date")
    private LocalDate expirationDate;

    @Column(name = "role_relevant")
    private boolean roleRelevant;

    private boolean paid;

    @Column(name = "cost_eur")
    private BigDecimal costEur;

    @Enumerated(EnumType.STRING)
    private CertificationState state;

    @Column(name = "evidence_reference")
    private String evidenceReference;

    @Column(name = "evidence_object_key")
    private String evidenceObjectKey;

    @Column(name = "evidence_sha256")
    private String evidenceSha256;

    @Column(name = "evidence_content_type")
    private String evidenceContentType;

    @Column(name = "evidence_file_name")
    private String evidenceFileName;

    @Column(name = "renews_certification_id")
    private String renewsCertificationId;

    @Column(name = "decided_by_person_id")
    private UUID decidedByPersonId;

    @Column(name = "decided_at")
    private Instant decidedAt;

    @Column(name = "validated_on")
    private LocalDate validatedOn;

    @Column(name = "decision_comment")
    private String decisionComment;

    @Column(name = "created_at")
    private Instant createdAt;

    @Column(name = "updated_at")
    private Instant updatedAt;

    @Version
    private Long version;

    static Certification register(NewCertification registration, Instant now) {
        Certification certification = new Certification();
        certification.certificationId = registration.certificationId();
        certification.personId = registration.personId();
        certification.name = registration.name();
        certification.issuer = registration.issuer();
        certification.obtainedDate = registration.obtainedDate();
        certification.expirationDate = registration.expirationDate();
        certification.roleRelevant = registration.roleRelevant();
        certification.paid = registration.paid();
        certification.costEur = registration.costEur();
        certification.state = CertificationState.PENDING_VALIDATION;
        certification.evidenceReference = registration.evidenceReference();
        certification.attachFile(registration.evidenceFile());
        certification.renewsCertificationId = registration.renewsCertificationId();
        certification.createdAt = now;
        certification.updatedAt = now;
        return certification;
    }

    boolean isPending() {
        return state == CertificationState.PENDING_VALIDATION;
    }

    boolean hasEvidenceFile() {
        return evidenceObjectKey != null;
    }

    void validate(UUID deciderPersonId, String comment, Instant now) {
        requirePending();
        decide(CertificationState.VALIDATED, deciderPersonId, comment, now);
        this.validatedOn = LocalDate.ofInstant(now, ZoneOffset.UTC);
    }

    void settleImported(CertificationState imported, Instant now) {
        requirePending();
        this.state = imported;
        this.updatedAt = now;
    }

    void reject(UUID deciderPersonId, String comment, Instant now) {
        requirePending();
        decide(CertificationState.REJECTED, deciderPersonId, comment, now);
    }

    void expire(Instant now) {
        if (state != CertificationState.VALIDATED) {
            throw new IllegalStateException("Only a validated certification can expire");
        }
        this.state = CertificationState.EXPIRED;
        this.updatedAt = now;
    }

    private void decide(CertificationState decision, UUID deciderPersonId, String comment, Instant now) {
        this.state = decision;
        this.decidedByPersonId = deciderPersonId;
        this.decisionComment = comment;
        this.decidedAt = now;
        this.updatedAt = now;
    }

    private void attachFile(StoredEvidence file) {
        if (file != null) {
            this.evidenceObjectKey = file.objectKey();
            this.evidenceSha256 = file.sha256();
            this.evidenceContentType = file.contentType();
            this.evidenceFileName = file.fileName();
        }
    }

    private void requirePending() {
        if (!isPending()) {
            throw new IllegalStateException("The certification is no longer pending validation");
        }
    }
}
