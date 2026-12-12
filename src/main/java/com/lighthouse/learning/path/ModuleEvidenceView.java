package com.lighthouse.learning.path;

import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;

public record ModuleEvidenceView(String activityId, LocalDate completedOn, int evidenceCount) {

    private static final Comparator<CompletionRecord> EARLIEST_FIRST = Comparator.comparing(CompletionRecord::completedOn)
            .thenComparing(CompletionRecord::activityId);

    static ModuleEvidenceView of(List<CompletionRecord> records) {
        CompletionRecord earliest = records.stream().min(EARLIEST_FIRST).orElseThrow();
        int distinctActivities = (int) records.stream().map(CompletionRecord::activityId).distinct().count();
        return new ModuleEvidenceView(earliest.activityId(), earliest.completedOn(), distinctActivities);
    }
}
