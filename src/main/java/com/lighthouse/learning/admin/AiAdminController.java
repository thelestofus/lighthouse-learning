package com.lighthouse.learning.admin;

import com.lighthouse.learning.assistant.AiRoute;
import com.lighthouse.learning.assistant.IntegrationsAdminClient;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/learning/admin/ai")
@PreAuthorize("hasRole('ADMIN')")
public class AiAdminController {
    private final AiUsageReport usage;
    private final AiFeedbackReport feedback;
    private final AiPrompts prompts;
    private final IntegrationsAdminClient integrations;

    record PromptPublication(@NotNull @PositiveOrZero Integer revision,
            @NotNull Map<@NotBlank String, @NotNull @Size(max = 8000) String> parts) {
    }

    @GetMapping("/usage")
    AiUsageReport.Report usage(@RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return usage.get(from, to);
    }

    @GetMapping("/feedback")
    AiFeedbackReport.Report feedback(@RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return feedback.get(from, to);
    }

    @GetMapping("/prompt")
    AiPrompts.Editor prompt() {
        return prompts.editor();
    }

    @PutMapping("/prompt")
    AiPrompts.Editor publishPrompt(@Valid @RequestBody PromptPublication publication) {
        return prompts.publish(publication.revision(), publication.parts());
    }

    @GetMapping("/prompt-sections")
    List<AiPrompts.SectionDefault> promptSections() {
        return prompts.sectionDefaults();
    }

    @GetMapping("/routes")
    List<AiRoute> routes() {
        return integrations.routes();
    }
}
