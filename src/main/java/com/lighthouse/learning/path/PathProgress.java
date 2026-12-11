package com.lighthouse.learning.path;

import java.util.List;
import java.util.Set;

record PathProgress(int mandatoryModules, int completedModules, Integer percent, PathStatus status, String validationError) {

    static final String NO_MANDATORY_MODULES = "path-has-no-mandatory-modules";

    static PathProgress of(List<LearningPathModule> modules, Set<String> completedCourseIds) {
        List<LearningPathModule> mandatory = modules.stream().filter(LearningPathModule::isMandatory).toList();
        int completed = (int) mandatory.stream().filter(module -> completedCourseIds.contains(module.getCourseId())).count();
        if (mandatory.isEmpty()) {
            return new PathProgress(0, 0, null, PathStatus.NOT_APPLICABLE, NO_MANDATORY_MODULES);
        }
        return new PathProgress(mandatory.size(), completed, completed * 100 / mandatory.size(), statusOf(completed, mandatory.size()),
                null);
    }

    private static PathStatus statusOf(int completed, int mandatory) {
        if (completed == 0) {
            return PathStatus.NOT_STARTED;
        }
        return completed == mandatory ? PathStatus.COMPLETE : PathStatus.IN_PROGRESS;
    }
}
