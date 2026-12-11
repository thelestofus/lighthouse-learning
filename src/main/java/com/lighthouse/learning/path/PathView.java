package com.lighthouse.learning.path;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public record PathView(String id, UUID personId, String pathId, String title, LocalDate assignedOn, LocalDate dueOn,
        int mandatoryModules, int completedModules, Integer percent, PathStatus status, String validationError,
        List<PathModuleView> modules) {
}
