package com.lighthouse.learning.catalog;

import com.lighthouse.learning.platform.security.CurrentUser;
import jakarta.validation.Valid;
import java.time.Duration;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/learning/catalog")
public class CourseCoverController {

    private static final CacheControl STORED = CacheControl.maxAge(Duration.ofDays(1)).cachePrivate();

    private final CourseCoverService covers;
    private final CurrentUser currentUser;

    @PutMapping(value = "/{courseId}/cover", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasRole('TRAINING')")
    CourseView replace(@PathVariable String courseId, @RequestPart("file") MultipartFile file) {
        return covers.replace(currentUser.require(), courseId, file);
    }

    @DeleteMapping("/{courseId}/cover")
    @PreAuthorize("hasRole('TRAINING')")
    CourseView remove(@PathVariable String courseId) {
        return covers.remove(currentUser.require(), courseId);
    }

    @GetMapping("/{courseId}/cover")
    @PreAuthorize("hasAnyRole('EMPLOYEE', 'MANAGER', 'TRAINING')")
    ResponseEntity<byte[]> read(@PathVariable String courseId) {
        return image(covers.read(courseId), STORED);
    }

    @PostMapping(value = "/cover-drafts", consumes = MediaType.APPLICATION_JSON_VALUE)
    @PreAuthorize("hasRole('TRAINING')")
    ResponseEntity<byte[]> draft(@AuthenticationPrincipal Jwt token, @Valid @RequestBody CoverDraftCommand command) {
        return image(covers.draft(token.getTokenValue(), command), CacheControl.noStore());
    }

    private static ResponseEntity<byte[]> image(CoverImage image, CacheControl cacheControl) {
        return ResponseEntity.ok()
                .cacheControl(cacheControl)
                .header("X-Content-Type-Options", "nosniff")
                .contentType(MediaType.parseMediaType(image.contentType()))
                .body(image.content());
    }
}
