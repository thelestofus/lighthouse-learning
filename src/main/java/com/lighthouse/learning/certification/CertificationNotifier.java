package com.lighthouse.learning.certification;

import com.lighthouse.learning.notification.NotificationService;
import java.util.Map;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
class CertificationNotifier {

    static final String VALIDATED = "CERTIFICATION_VALIDATED";
    static final String REJECTED = "CERTIFICATION_REJECTED";
    static final String EXPIRED = "CERTIFICATION_EXPIRED";

    private final NotificationService notifications;

    void decided(Certification certification, UUID sourceEventId) {
        String type = switch (certification.getState()) {
            case VALIDATED -> VALIDATED;
            case REJECTED -> REJECTED;
            case EXPIRED -> EXPIRED;
            case PENDING_VALIDATION -> throw new IllegalStateException("A pending certification has no decision to notify");
        };
        notifications.notify(certification.getPersonId(), type, Map.of("certificationId", certification.getCertificationId(),
                "state", certification.getState().name()), sourceEventId);
    }
}
