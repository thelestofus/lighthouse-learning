package com.lighthouse.learning.certification;

import com.lighthouse.learning.platform.web.ApiException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
class EvidenceUploadLimit {

    static final int MAX_UPLOADS = 5;
    static final Duration WINDOW = Duration.ofMinutes(10);

    private final CertificationRepository certifications;
    private final Clock clock;

    void require(UUID personId) {
        Instant now = clock.instant();
        List<Instant> recent = certifications.findUploadTimesSince(personId, now.minus(WINDOW), PageRequest.of(0, MAX_UPLOADS));
        if (recent.size() >= MAX_UPLOADS) {
            long retryAfter = Duration.between(now, recent.get(0).plus(WINDOW)).toSeconds();
            throw ApiException.tooManyRequests("Too many evidence uploads. Try again later.", retryAfter);
        }
    }
}
