package com.lighthouse.learning.certification;

import com.lighthouse.learning.people.PeopleDirectory;
import com.lighthouse.learning.people.Person;
import com.lighthouse.learning.platform.security.LighthouseRole;
import com.lighthouse.learning.platform.web.ApiException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
class CertificationAccess {

    private final PeopleDirectory directory;

    boolean canView(LighthouseRole role, Person viewer, Certification certification) {
        return viewer.personId().equals(certification.getPersonId())
                || role == LighthouseRole.TRAINING
                || directory.isDirectReport(viewer.personId(), certification.getPersonId());
    }

    static ApiException notFound() {
        return ApiException.notFound("Certification not found.");
    }
}
