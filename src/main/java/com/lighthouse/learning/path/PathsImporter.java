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
        boolean pathChanged = savePath(pathId.get(), record.text("PathName").orElse(pathId.get()));
        int sequence = record.integer("Sequence").orElse(record.rowNumber());
        boolean moduleChanged = saveModule(pathId.get(), moduleId.get(), courseId.get(), mandatory.get(), sequence);
        return pathChanged || moduleChanged ? ImportOutcome.APPLIED : ImportOutcome.UNCHANGED;
    }

    private boolean savePath(String pathId, String name) {
        Optional<LearningPath> existing = paths.findById(pathId);
        if (existing.isPresent()) {
            return existing.get().rename(name);
        }
        paths.save(new LearningPath(pathId, name));
        return true;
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
