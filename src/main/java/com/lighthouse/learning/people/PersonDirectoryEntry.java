package com.lighthouse.learning.people;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PostLoad;
import jakarta.persistence.PostPersist;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;
import java.time.Instant;
import java.util.Locale;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.springframework.data.domain.Persistable;

@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Table(name = "person_directory")
public class PersonDirectoryEntry implements Persistable<UUID> {

    @Id
    @Column(name = "person_id")
    private UUID personId;

    @Column(name = "email_key")
    private String emailKey;

    @Column(name = "display_name")
    private String displayName;

    private boolean active;

    private String category;

    @Column(name = "primary_bu")
    private String primaryBu;

    @Column(name = "manager_person_id")
    private UUID managerPersonId;

    @Column(name = "run_id")
    private UUID runId;

    @Column(name = "updated_at")
    private Instant updatedAt;

    @Transient
    private boolean fresh = true;

    PersonDirectoryEntry(UUID runId, Instant updatedAt, Person person) {
        this.personId = person.personId();
        this.emailKey = person.emailKey().strip().toLowerCase(Locale.ROOT);
        this.displayName = person.displayName();
        this.active = person.active();
        this.category = person.category();
        this.primaryBu = person.primaryBu();
        this.managerPersonId = person.managerPersonId();
        this.runId = runId;
        this.updatedAt = updatedAt;
    }

    Person toPerson() {
        return new Person(personId, emailKey, displayName, active, category, primaryBu, managerPersonId);
    }

    @Override
    public UUID getId() {
        return personId;
    }

    @Override
    public boolean isNew() {
        return fresh;
    }

    @PostLoad
    @PostPersist
    void markStored() {
        this.fresh = false;
    }
}
