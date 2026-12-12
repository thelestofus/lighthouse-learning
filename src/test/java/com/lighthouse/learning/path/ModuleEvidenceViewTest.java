package com.lighthouse.learning.path;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ModuleEvidenceViewTest {

    private static final UUID PERSON = UUID.fromString("00000000-0000-0000-0000-0000000000e1");

    @Test
    void usesTheEarliestCompletionAndCountsDistinctActivities() {
        ModuleEvidenceView evidence = ModuleEvidenceView.of(List.of(record("ACT-2", "2026-12-03"), record("ACT-1", "2026-12-05"),
                record("ACT-3", "2026-12-01")));

        assertThat(evidence).isEqualTo(new ModuleEvidenceView("ACT-3", LocalDate.parse("2026-12-01"), 3));
    }

    @Test
    void breaksTiesOnTheActivityId() {
        ModuleEvidenceView evidence = ModuleEvidenceView.of(List.of(record("ACT-B", "2026-12-01"), record("ACT-A", "2026-12-01")));

        assertThat(evidence.activityId()).isEqualTo("ACT-A");
        assertThat(evidence.evidenceCount()).isEqualTo(2);
    }

    private static CompletionRecord record(String activityId, String completedOn) {
        return new CompletionRecord(PERSON, "C1", activityId, LocalDate.parse(completedOn));
    }
}
