package com.lighthouse.learning.path;

import java.time.LocalDate;
import java.util.List;

public record PathDefinition(String pathId, String title, long revision, List<Module> modules, boolean available,
        LocalDate assignedOn, LocalDate dueOn, Integer percent) {

    public record Module(String courseId, String title, boolean mandatory, boolean active) {
    }
}
