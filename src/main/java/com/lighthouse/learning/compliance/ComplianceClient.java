package com.lighthouse.learning.compliance;

import com.lighthouse.learning.platform.web.ApiException;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

@Component
@RequiredArgsConstructor
public class ComplianceClient {

    private final RestClient complianceRestClient;

    public List<Obligation> obligationsOf(String userToken, UUID personId) {
        try {
            PersonDetail detail = complianceRestClient.get()
                    .uri("/api/compliance/team/{personId}", personId)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + userToken)
                    .retrieve()
                    .body(PersonDetail.class);
            return detail == null || detail.obligations() == null ? List.of() : detail.obligations();
        } catch (RestClientException exception) {
            throw unavailable();
        }
    }

    public List<TeamMember> overdueTeam(String userToken) {
        try {
            Team team = complianceRestClient.get()
                    .uri("/api/compliance/team")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + userToken)
                    .retrieve()
                    .body(Team.class);
            if (team == null || team.rows() == null) {
                throw unavailable();
            }
            return team.rows().stream().filter(member -> member.overdueCount() > 0).toList();
        } catch (RestClientException exception) {
            throw unavailable();
        }
    }

    public Set<String> ownObligationCourseIds(String userToken) {
        try {
            OwnObligations own = complianceRestClient.get()
                    .uri("/api/compliance/me/obligations")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + userToken)
                    .retrieve()
                    .body(OwnObligations.class);
            return own == null || own.evidence() == null ? Set.of() : own.evidence().stream()
                    .map(OwnEvidence::courseId).collect(Collectors.toSet());
        } catch (HttpClientErrorException.NotFound exception) {
            return Set.of();
        } catch (RestClientException exception) {
            throw unavailable();
        }
    }

    private static ApiException unavailable() {
        return ApiException.serviceUnavailable("compliance-unavailable", "The compliance data is not available right now.");
    }

    private record Team(List<TeamMember> rows) {
    }

    public record TeamMember(UUID id, int overdueCount) {
    }

    public record Obligation(String courseId, LocalDate dueDate, LocalDate completedOn, String state) {

        public boolean isOverdue() {
            return isOpen() && "Non-Compliant".equals(state);
        }

        public boolean isOpen() {
            return completedOn == null;
        }
    }

    private record PersonDetail(List<Obligation> obligations) {
    }

    private record OwnObligations(List<OwnEvidence> evidence) {
    }

    private record OwnEvidence(String courseId) {
    }
}
