package com.lighthouse.learning.certification;

import com.lighthouse.learning.people.CurrentPerson;
import com.lighthouse.learning.platform.security.CurrentUser;
import com.lighthouse.learning.platform.web.PageView;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/learning/certifications")
public class CertificationController {

    private final CertificationService certifications;
    private final CertificationQueryService queries;
    private final CertificationDecisionService decisions;
    private final EvidenceReader evidence;
    private final CurrentUser currentUser;
    private final CurrentPerson currentPerson;

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('EMPLOYEE', 'MANAGER', 'TRAINING')")
    CertificationView register(@Valid @RequestBody CertificationCommand command) {
        return certifications.register(currentUser.require(), currentPerson.require(), command, null);
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('EMPLOYEE', 'MANAGER', 'TRAINING')")
    CertificationView registerWithFile(@Valid @ModelAttribute CertificationCommand command,
            @RequestPart(name = "evidence", required = false) MultipartFile file) {
        return certifications.register(currentUser.require(), currentPerson.require(), command, file);
    }

    @GetMapping("/mine")
    @PreAuthorize("hasAnyRole('EMPLOYEE', 'MANAGER', 'TRAINING')")
    PageView<CertificationView> mine(@RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return queries.mine(currentPerson.require().personId(), page, size);
    }

    @GetMapping("/team")
    @PreAuthorize("hasRole('MANAGER')")
    PageView<CertificationView> team(@RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return queries.team(currentPerson.require().personId(), page, size);
    }

    @GetMapping
    @PreAuthorize("hasRole('TRAINING')")
    PageView<CertificationView> all(@RequestParam Optional<CertificationState> state,
            @RequestParam(defaultValue = "0") @Min(0) int page, @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return queries.all(state, page, size);
    }

    @GetMapping("/{certificationId}")
    @PreAuthorize("hasAnyRole('EMPLOYEE', 'MANAGER', 'TRAINING')")
    CertificationView get(@PathVariable String certificationId) {
        return queries.get(currentUser.require().role(), currentPerson.require(), certificationId);
    }

    @GetMapping("/{certificationId}/evidence")
    @PreAuthorize("hasAnyRole('EMPLOYEE', 'MANAGER', 'TRAINING')")
    ResponseEntity<byte[]> evidence(@PathVariable String certificationId) {
        EvidenceContent content = evidence.read(currentUser.require().role(), currentPerson.require(), certificationId);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(content.contentType()))
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment().filename(content.fileName()).build().toString())
                .header("X-Content-Type-Options", "nosniff")
                .cacheControl(CacheControl.noStore())
                .body(content.bytes());
    }

    @PostMapping("/{certificationId}/decisions")
    @PreAuthorize("hasRole('TRAINING')")
    CertificationView decide(@PathVariable String certificationId, @Valid @RequestBody CertificationDecisionCommand command,
            @RequestHeader("Idempotency-Key") @Size(min = 8, max = 64) String idempotencyKey) {
        return decisions.decide(currentUser.require(), currentPerson.require(), certificationId, command, idempotencyKey);
    }
}
