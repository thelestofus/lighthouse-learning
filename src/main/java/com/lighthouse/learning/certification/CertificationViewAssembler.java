package com.lighthouse.learning.certification;

import com.lighthouse.learning.people.PeopleDirectory;
import com.lighthouse.learning.people.Person;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
class CertificationViewAssembler {

    private final PeopleDirectory directory;

    CertificationView assemble(Certification certification) {
        return assemble(List.of(certification)).get(0);
    }

    List<CertificationView> assemble(List<Certification> certifications) {
        Map<UUID, Person> people = directory.peopleOf(certifications.stream().map(Certification::getPersonId).distinct().toList());
        return certifications.stream().map(certification -> viewOf(certification, people.get(certification.getPersonId()))).toList();
    }

    private static CertificationView viewOf(Certification certification, Person owner) {
        return new CertificationView(certification.getCertificationId(), certification.getPersonId(),
                owner == null ? null : owner.displayName(), certification.getName(), certification.getIssuer(),
                certification.getObtainedDate(), certification.getExpirationDate(), certification.isRoleRelevant(),
                certification.isPaid(), certification.getCostEur(), certification.getState(),
                certification.getEvidenceReference(), certification.hasEvidenceFile(), certification.getEvidenceFileName(),
                certification.getEvidenceContentType(), certification.getRenewsCertificationId(), certification.getDecidedAt(),
                certification.getDecisionComment(), certification.getCreatedAt(), certification.getVersion());
    }
}
