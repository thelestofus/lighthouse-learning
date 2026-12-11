package com.lighthouse.learning.access;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDate;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Table(name = "platform_access")
class PlatformAccess {

    @Id
    @Column(name = "access_id")
    private String accessId;

    @Column(name = "person_id")
    private UUID personId;

    private String platform;

    @Enumerated(EnumType.STRING)
    private PlatformAccessState state;

    @Column(name = "renewal_date")
    private LocalDate renewalDate;

    PlatformAccess(String accessId, UUID personId, String platform, PlatformAccessState state, LocalDate renewalDate) {
        this.accessId = accessId;
        this.personId = personId;
        this.platform = platform;
        this.state = state;
        this.renewalDate = renewalDate;
    }
}
