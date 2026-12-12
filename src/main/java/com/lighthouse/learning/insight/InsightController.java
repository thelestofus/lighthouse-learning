package com.lighthouse.learning.insight;

import com.lighthouse.learning.people.CurrentPerson;
import com.lighthouse.learning.platform.security.CurrentUser;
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
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import tools.jackson.databind.JsonNode;

@RestController
@RequiredArgsConstructor
public class InsightController {

    private static final String LANGUAGE = "en|pt|es|fr";
    private static final String KIND = "[a-z][a-z-]{2,39}";

    private final InsightService insights;
    private final CurrentUser currentUser;
    private final CurrentPerson currentPerson;

    @PostMapping(value = "/api/learning/insights/certificate-reading", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAnyRole('EMPLOYEE', 'TRAINING')")
    ResponseEntity<JsonNode> readCertificate(@AuthenticationPrincipal Jwt token, @RequestParam @Pattern(regexp = LANGUAGE) String language,
            @RequestPart("file") MultipartFile file) {
        return noStore(insights.readCertificate(token.getTokenValue(), language, file));
    }

    @PostMapping(value = "/api/learning/insights/{kind}", consumes = MediaType.APPLICATION_JSON_VALUE)
    @PreAuthorize("hasAnyRole('EMPLOYEE', 'MANAGER', 'TRAINING', 'FINANCE')")
    ResponseEntity<JsonNode> generate(@AuthenticationPrincipal Jwt token, @PathVariable @Pattern(regexp = KIND) String kind,
            @RequestBody JsonNode body) {
        return noStore(insights.generate(token.getTokenValue(), kind, body));
    }

    @GetMapping("/api/learning/certifications/{certificationId}/document-reading")
    @PreAuthorize("hasRole('TRAINING')")
    ResponseEntity<JsonNode> readCertification(@AuthenticationPrincipal Jwt token, @PathVariable String certificationId,
            @RequestParam @Pattern(regexp = LANGUAGE) String language) {
        return noStore(insights.readCertification(token.getTokenValue(), currentUser.require().role(), currentPerson.require(),
                certificationId, language));
    }

    private static ResponseEntity<JsonNode> noStore(JsonNode body) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).contentType(MediaType.APPLICATION_JSON).body(body);
    }
}
