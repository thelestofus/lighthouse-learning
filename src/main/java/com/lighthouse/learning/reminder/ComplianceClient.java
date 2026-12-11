package com.lighthouse.learning.reminder;

import com.lighthouse.learning.platform.web.ApiException;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

@Component
@RequiredArgsConstructor
class ComplianceClient {

    private final RestClient complianceRestClient;

    List<Obligation> obligationsOf(String userToken, UUID personId) {
        try {
            PersonDetail detail = complianceRestClient.get()
                    .uri("/api/compliance/team/{personId}", personId)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + userToken)
                    .retrieve()
                    .body(PersonDetail.class);
            return detail == null || detail.obligations() == null ? List.of() : detail.obligations();
        } catch (RestClientException exception) {
            throw ApiException.serviceUnavailable("compliance-unavailable", "The compliance data is not available right now.");
        }
    }

    record Obligation(String courseId, LocalDate dueDate, LocalDate completedOn) {

        boolean isOpen() {
            return completedOn == null;
        }
    }

    private record PersonDetail(List<Obligation> obligations) {
    }
}
