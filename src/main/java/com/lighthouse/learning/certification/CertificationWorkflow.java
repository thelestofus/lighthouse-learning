package com.lighthouse.learning.certification;

import com.lighthouse.learning.people.PeopleDirectory;
import com.lighthouse.learning.platform.messaging.EventPublisher;
import java.time.Clock;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
class CertificationWorkflow {

    static final String VALIDATED = "learning.certification.validated";
    static final String REJECTED = "learning.certification.rejected";
    static final String EXPIRED = "learning.certification.expired";

    private final CertificationRepository certifications;
    private final EventPublisher events;
    private final CertificationNotifier notifier;
    private final PeopleDirectory directory;
    private final Clock clock;

    @Transactional(propagation = Propagation.MANDATORY)
    Certification register(NewCertification registration) {
        return certifications.saveAndFlush(Certification.register(registration, clock.instant()));
    }

    @Transactional(propagation = Propagation.MANDATORY)
    void validate(Certification certification, UUID deciderPersonId, String comment, boolean notify) {
        certification.validate(deciderPersonId, comment, clock.instant());
        publishDecision(certification, VALIDATED, notify);
    }

    @Transactional(propagation = Propagation.MANDATORY)
    void reject(Certification certification, UUID deciderPersonId, String comment, boolean notify) {
        certification.reject(deciderPersonId, comment, clock.instant());
        publishDecision(certification, REJECTED, notify);
    }

    @Transactional(propagation = Propagation.MANDATORY)
    void settleImported(Certification certification, CertificationState imported, boolean notify) {
        certification.settleImported(imported, clock.instant());
        publishDecision(certification, imported == CertificationState.VALIDATED ? VALIDATED : REJECTED, notify);
    }

    @Transactional(propagation = Propagation.MANDATORY)
    void expire(Certification certification, boolean notify) {
        certification.expire(clock.instant());
        publishDecision(certification, EXPIRED, notify);
    }

    private void publishDecision(Certification certification, String eventType, boolean notify) {
        certifications.saveAndFlush(certification);
        String emailKey = directory.emailKeyOf(certification.getPersonId()).orElse(null);
        UUID eventId = events.publish(eventType, CertificationEventPayload.of(certification, emailKey));
        if (notify) {
            notifier.decided(certification, eventId);
        }
    }
}
