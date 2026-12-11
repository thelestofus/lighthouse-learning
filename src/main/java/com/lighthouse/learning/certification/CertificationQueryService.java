package com.lighthouse.learning.certification;

import com.lighthouse.learning.people.PeopleDirectory;
import com.lighthouse.learning.people.Person;
import com.lighthouse.learning.platform.security.LighthouseRole;
import com.lighthouse.learning.platform.web.PageView;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class CertificationQueryService {

    private final CertificationRepository certifications;
    private final CertificationViewAssembler assembler;
    private final CertificationAccess access;
    private final PeopleDirectory directory;

    @Transactional(readOnly = true)
    public PageView<CertificationView> mine(UUID personId, int page, int size) {
        return toView(certifications.findByPersonId(personId, pageable(page, size)));
    }

    @Transactional(readOnly = true)
    public PageView<CertificationView> team(UUID managerPersonId, int page, int size) {
        List<UUID> reports = directory.directReports(managerPersonId).stream().map(Person::personId).toList();
        Pageable pageable = pageable(page, size);
        return toView(reports.isEmpty() ? Page.empty(pageable) : certifications.findByPersonIdIn(reports, pageable));
    }

    @Transactional(readOnly = true)
    public PageView<CertificationView> all(Optional<CertificationState> state, int page, int size) {
        Pageable pageable = pageable(page, size);
        return toView(state.map(found -> certifications.findByState(found, pageable)).orElseGet(() -> certifications.findAll(pageable)));
    }

    @Transactional(readOnly = true)
    public CertificationView get(LighthouseRole role, Person viewer, String certificationId) {
        return assembler.assemble(visible(role, viewer, certificationId));
    }

    @Transactional(readOnly = true)
    public CertificationView current(String certificationId) {
        return assembler.assemble(certifications.findById(certificationId).orElseThrow(CertificationAccess::notFound));
    }

    @Transactional(readOnly = true)
    Certification visible(LighthouseRole role, Person viewer, String certificationId) {
        return certifications.findById(certificationId)
                .filter(found -> access.canView(role, viewer, found))
                .orElseThrow(CertificationAccess::notFound);
    }

    private PageView<CertificationView> toView(Page<Certification> found) {
        return PageView.of(found, assembler.assemble(found.getContent()));
    }

    private static Pageable pageable(int page, int size) {
        return PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt", "certificationId"));
    }
}
