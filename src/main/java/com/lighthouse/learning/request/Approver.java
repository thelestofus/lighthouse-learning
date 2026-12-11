package com.lighthouse.learning.request;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;
import java.io.Serializable;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@IdClass(Approver.Key.class)
@Table(name = "approver")
class Approver {

    @Id
    @Enumerated(EnumType.STRING)
    private RequestStage stage;

    @Id
    @Column(name = "person_id")
    private UUID personId;

    Approver(RequestStage stage, UUID personId) {
        this.stage = stage;
        this.personId = personId;
    }

    record Key(RequestStage stage, UUID personId) implements Serializable {
    }
}
