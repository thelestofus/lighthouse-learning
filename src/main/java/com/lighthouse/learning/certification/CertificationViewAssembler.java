package com.lighthouse.learning.certification;

import com.lighthouse.learning.people.PeopleDirectory;
import com.lighthouse.learning.people.Person;
import com.lighthouse.learning.request.CertificationRequestLink;
import com.lighthouse.learning.request.CertificationRequests;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
class CertificationViewAssembler {

    private final PeopleDirectory directory;
    private final CertificationRequests requests;
    private final CertificationRepository repository;

    CertificationView assemble(Certification certification) {
        return assemble(List.of(certification)).get(0);
    }

    List<CertificationView> assemble(List<Certification> certifications) {
        Map<UUID, Person> people = directory.peopleOf(certifications.stream().map(Certification::getPersonId).distinct().toList());
        List<String> ids = certifications.stream().map(Certification::getCertificationId).toList();
        Map<String, CertificationRequestLink> links = requests.linksOf(ids);
        Map<String, String> renewers = renewersOf(ids);
        return certifications.stream().map(certification -> viewOf(certification, people.get(certification.getPersonId()),
                links.get(certification.getCertificationId()), renewers.get(certification.getCertificationId()))).toList();
    }

    private Map<String, String> renewersOf(List<String> ids) {
        Map<String, String> renewers = new HashMap<>();
        repository.findByRenewsCertificationIdInOrderByCreatedAtDesc(ids).stream()
                .filter(CertificationViewAssembler::isInForce)
                .forEach(renewer -> renewers.putIfAbsent(renewer.getRenewsCertificationId(), renewer.getCertificationId()));
        return renewers;
    }

    private static boolean isInForce(Certification renewal) {
        return renewal.isRoleRelevant()
                && (renewal.getState() == CertificationState.VALIDATED || renewal.getState() == CertificationState.EXPIRED);
    }

    private static CertificationView viewOf(Certification certification, Person owner, CertificationRequestLink link,
            String renewedBy) {
        return new CertificationView(certification.getCertificationId(), certification.getPersonId(),
                owner == null ? null : owner.displayName(), certification.getName(), certification.getIssuer(),
                certification.getObtainedDate(), certification.getExpirationDate(), certification.isRoleRelevant(),
                certification.isPaid(), certification.getCostEur(), certification.getState(),
                certification.getEvidenceReference(), certification.hasEvidenceFile(), certification.getEvidenceFileName(),
                certification.getEvidenceContentType(), certification.getRenewsCertificationId(), certification.getDecidedAt(),
                certification.getDecisionComment(), certification.getCreatedAt(), certification.getVersion(),
                link == null ? null : link.requestId(), link == null ? null : link.state(),
                link == null ? null : link.stage(), certification.getValidatedOn(), renewedBy);
    }
}
