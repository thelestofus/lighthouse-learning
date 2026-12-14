package com.lighthouse.learning.path;

import com.lighthouse.learning.dataset.DatasetBatch;
import com.lighthouse.learning.dataset.DatasetImporter;
import com.lighthouse.learning.dataset.DatasetRecord;
import com.lighthouse.learning.dataset.ImportOutcome;
import com.lighthouse.learning.dataset.ImportTally;
import com.lighthouse.learning.platform.audit.AuditService;
import com.lighthouse.learning.platform.logging.OperationLog;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@Slf4j
class PathsImporter implements DatasetImporter {

    private final LearningPathRepository paths;
    private final LearningPathModuleRepository modules;
    private final AuditService audit;

    @Override
    public String datasetType() {
        return "LEARNING_PATHS";
    }

    @Override
    public void apply(DatasetBatch batch) {
        OperationLog operation = OperationLog.start(log, "path.import");
        ImportTally tally = new ImportTally();
        batch.records().forEach(record -> tally.add(importOne(record)));
        tally.report(operation, audit, datasetType());
    }

    private ImportOutcome importOne(DatasetRecord record) {
        Optional<String> pathId = record.text("PathID");
        Optional<String> moduleId = record.text("ModuleID");
        Optional<String> courseId = record.text("CourseID");
        Optional<Boolean> mandatory = record.bool("Mandatory");
        if (pathId.isEmpty() || moduleId.isEmpty() || courseId.isEmpty() || mandatory.isEmpty()) {
            return ImportOutcome.SKIPPED;
        }
        Optional<LearningPath> existing = paths.findForUpdate(pathId.get());
        String title = record.text("PathName").orElseGet(() -> existing.map(LearningPath::getName).orElse(pathId.get()));
        LearningPath path = existing.orElseGet(() -> paths.save(new LearningPath(pathId.get(), title)));
        boolean pathChanged = existing.isEmpty() || path.rename(title);
        int sequence = record.integer("Sequence").orElse(record.rowNumber());
        boolean moduleChanged = saveModule(pathId.get(), moduleId.get(), courseId.get(), mandatory.get(), sequence);
        if (existing.isPresent() && (pathChanged || moduleChanged)) path.changed();
        return pathChanged || moduleChanged ? ImportOutcome.APPLIED : ImportOutcome.UNCHANGED;
    }

    private boolean saveModule(String pathId, String moduleId, String courseId, boolean mandatory, int sequence) {
        Optional<LearningPathModule> existing = modules.findById(new LearningPathModule.Key(pathId, moduleId));
        if (existing.isPresent()) {
            return existing.get().redefine(courseId, mandatory, sequence);
        }
        modules.save(new LearningPathModule(pathId, moduleId, courseId, mandatory, sequence));
        return true;
    }
}
