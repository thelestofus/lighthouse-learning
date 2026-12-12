package com.lighthouse.learning.request;

import com.lighthouse.learning.people.Person;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.Collection;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class CertificationRequests {

    private final RequestWorkflow workflow;
    private final TrainingRequestRepository requests;
    private final Clock clock;

    @Transactional(propagation = Propagation.MANDATORY)
    public CertificationRequestLink open(Person requester, String certificationId, BigDecimal costEur, String justification) {
        workflow.requireManager(requester);
        TrainingRequest request = workflow.open(new NewRequest(RequestIds.next(), requester, null, certificationId, costEur,
                justification, LocalDate.now(clock)), true);
        return CertificationRequestLink.of(request);
    }

    @Transactional(readOnly = true)
    public Map<String, CertificationRequestLink> linksOf(Collection<String> certificationIds) {
        return requests.findByCertificationIdIn(certificationIds).stream().map(CertificationRequestLink::of)
                .collect(Collectors.toMap(CertificationRequestLink::certificationId, Function.identity()));
    }
}
