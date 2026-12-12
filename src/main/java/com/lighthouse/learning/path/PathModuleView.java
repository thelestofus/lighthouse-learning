package com.lighthouse.learning.path;

import java.time.LocalDate;

public record PathModuleView(int number, String moduleId, String courseId, String title, String provider, boolean mandatory,
        boolean completed, LocalDate completedOn, ModuleEvidenceView completionEvidence) {
}
