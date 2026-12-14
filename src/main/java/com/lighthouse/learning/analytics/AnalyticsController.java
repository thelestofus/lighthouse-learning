package com.lighthouse.learning.analytics;

import jakarta.validation.constraints.Pattern;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.JsonNode;

@RestController
@RequestMapping("/api/learning/analytics/reports")
@PreAuthorize("hasAnyRole('EMPLOYEE', 'MANAGER', 'TRAINING', 'FINANCE')")
@RequiredArgsConstructor
public class AnalyticsController {

    private static final String REPORT_ID = "[a-z][a-z_]{2,39}";
    private static final String DATE = "\\d{4}-\\d{2}-\\d{2}";

    private final AnalyticsService analytics;

    @GetMapping
    ResponseEntity<JsonNode> reports(@AuthenticationPrincipal Jwt token) {
        return noStore(analytics.reports(token.getTokenValue()));
    }

    @GetMapping("/{id}")
    ResponseEntity<JsonNode> report(@AuthenticationPrincipal Jwt token, @PathVariable @Pattern(regexp = REPORT_ID) String id,
            @RequestParam(required = false) @Pattern(regexp = DATE) String from, @RequestParam(required = false) @Pattern(regexp = DATE) String to) {
        return noStore(analytics.report(token.getTokenValue(), id, from, to));
    }

    private static ResponseEntity<JsonNode> noStore(JsonNode body) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).contentType(MediaType.APPLICATION_JSON).body(body);
    }
}
