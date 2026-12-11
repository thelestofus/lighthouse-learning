package com.lighthouse.learning.request;

import com.lighthouse.learning.platform.audit.AuditService;
import com.lighthouse.learning.platform.logging.OperationLog;
import java.util.EnumMap;
import java.util.Map;

class ImportTally {

    private final Map<ImportOutcome, Integer> counts = new EnumMap<>(ImportOutcome.class);

    void add(ImportOutcome outcome) {
        counts.merge(outcome, 1, Integer::sum);
    }

    void report(OperationLog operation, AuditService audit, String datasetType) {
        int applied = counts.getOrDefault(ImportOutcome.APPLIED, 0);
        int skipped = counts.getOrDefault(ImportOutcome.SKIPPED, 0);
        audit.recordSystem(operation.name(), "dataset", datasetType, "success",
                Map.of("applied", String.valueOf(applied), "skipped", String.valueOf(skipped)));
        operation.success(Map.of("datasetType", datasetType, "count", applied, "recordsSkipped", skipped));
    }
}
