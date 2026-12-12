package com.lighthouse.learning.certification;

import java.util.Collection;
import java.util.Map;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@RequiredArgsConstructor
public class CertificationDirectory {

    private final CertificationRepository certifications;

    @Transactional(readOnly = true)
    public Map<String, String> namesOf(Collection<String> certificationIds) {
        return certifications.findAllById(certificationIds).stream()
                .collect(Collectors.toMap(Certification::getCertificationId, Certification::getName));
    }
}
