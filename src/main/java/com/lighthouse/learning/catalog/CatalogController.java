package com.lighthouse.learning.catalog;

import com.lighthouse.learning.platform.security.CurrentUser;
import com.lighthouse.learning.platform.web.PageView;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/learning/catalog")
public class CatalogController {

    private final CourseService courses;
    private final CurrentUser currentUser;
    private final CourseUsageQuery usage;

    @GetMapping
    @PreAuthorize("hasAnyRole('EMPLOYEE', 'MANAGER', 'TRAINING')")
    PageView<CourseView> list(@RequestParam(defaultValue = "") @Size(max = 100) String q,
            @RequestParam(defaultValue = "") @Size(max = 50) String provider,
            @RequestParam(required = false) Boolean active, @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return courses.list(q, provider, active, page, size);
    }

    @GetMapping("/{courseId}")
    @PreAuthorize("hasAnyRole('EMPLOYEE', 'MANAGER', 'TRAINING')")
    CourseView get(@PathVariable String courseId) {
        return courses.get(courseId);
    }

    @GetMapping("/{courseId}/usage")
    @PreAuthorize("hasRole('TRAINING')")
    CourseUsageQuery.Usage usage(@PathVariable String courseId) {
        return usage.get(courseId);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('TRAINING')")
    CourseView create(@Valid @RequestBody CourseCommand command) {
        return courses.create(currentUser.require(), command);
    }

    @PutMapping("/{courseId}")
    @PreAuthorize("hasRole('TRAINING')")
    CourseView update(@PathVariable String courseId, @Valid @RequestBody CourseCommand command) {
        return courses.update(currentUser.require(), courseId, command);
    }

    @PostMapping("/{courseId}/deactivate")
    @PreAuthorize("hasRole('TRAINING')")
    CourseView deactivate(@PathVariable String courseId) {
        return courses.deactivate(currentUser.require(), courseId);
    }
}
