package com.lighthouse.learning.path;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class PathProgressTest {

    private static final List<LearningPathModule> FIVE_MANDATORY = List.of(module("M1", "C1", true), module("M2", "C2", true),
            module("M3", "C3", true), module("M4", "C4", true), module("M5", "C5", true));

    @Test
    void threeOfFiveMandatoryModulesIsSixtyPercent() {
        PathProgress progress = PathProgress.of(FIVE_MANDATORY, Set.of("C1", "C2", "C3"));

        assertThat(progress.mandatoryModules()).isEqualTo(5);
        assertThat(progress.completedModules()).isEqualTo(3);
        assertThat(progress.percent()).isEqualTo(60);
        assertThat(progress.status()).isEqualTo(PathStatus.IN_PROGRESS);
    }

    @Test
    void optionalModulesNeverChangeTheDenominatorOrTheNumerator() {
        List<LearningPathModule> modules = List.of(module("M1", "C1", true), module("M2", "C2", true), module("M3", "C3", false));

        PathProgress progress = PathProgress.of(modules, Set.of("C1", "C3"));

        assertThat(progress.mandatoryModules()).isEqualTo(2);
        assertThat(progress.completedModules()).isEqualTo(1);
        assertThat(progress.percent()).isEqualTo(50);
    }

    @Test
    void completionOfEveryMandatoryModuleCompletesThePath() {
        PathProgress progress = PathProgress.of(FIVE_MANDATORY, Set.of("C1", "C2", "C3", "C4", "C5", "C9"));

        assertThat(progress.percent()).isEqualTo(100);
        assertThat(progress.status()).isEqualTo(PathStatus.COMPLETE);
    }

    @Test
    void noCompletionMeansNotStarted() {
        PathProgress progress = PathProgress.of(FIVE_MANDATORY, Set.of());

        assertThat(progress.percent()).isZero();
        assertThat(progress.status()).isEqualTo(PathStatus.NOT_STARTED);
    }

    @Test
    void aPathWithoutMandatoryModulesHasNoProgress() {
        PathProgress progress = PathProgress.of(List.of(module("M1", "C1", false)), Set.of("C1"));

        assertThat(progress.percent()).isNull();
        assertThat(progress.status()).isEqualTo(PathStatus.NOT_APPLICABLE);
        assertThat(progress.validationError()).isEqualTo(PathProgress.NO_MANDATORY_MODULES);
    }

    private static LearningPathModule module(String moduleId, String courseId, boolean mandatory) {
        return new LearningPathModule("LP001", moduleId, courseId, mandatory, 1);
    }
}
