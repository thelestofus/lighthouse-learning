package com.lighthouse.learning.path;

import com.lighthouse.learning.dataset.DatasetBatch;
import com.lighthouse.learning.dataset.DatasetImporter;
import com.lighthouse.learning.dataset.DatasetRecord;
import com.lighthouse.learning.dataset.ImportOutcome;
import com.lighthouse.learning.dataset.ImportTally;
import com.lighthouse.learning.people.PeopleDirectory;
import com.lighthouse.learning.people.Person;
import com.lighthouse.learning.platform.audit.AuditService;
import com.lighthouse.learning.platform.logging.OperationLog;
import java.time.Clock;
import java.time.LocalDate;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@Slf4j
class PathAssignmentsImporter implements DatasetImporter {

    private final PathAssignmentRepository assignments;
    private final LearningPathRepository paths;
    private final PeopleDirectory directory;
    private final AuditService audit;
    private final Clock clock;

    @Override
    public String datasetType() {
        return "LEARNING_PATH_ASSIGNMENTS";
    }

    @Override
    public void apply(DatasetBatch batch) {
        OperationLog operation = OperationLog.start(log, "path.assignment.import");
        ImportTally tally = new ImportTally();
        batch.records().forEach(record -> tally.add(importOne(record)));
        tally.report(operation, audit, datasetType());
    }

    private ImportOutcome importOne(DatasetRecord record) {
        Optional<String> assignmentId = record.text("PathAssignmentID");
        Optional<String> pathId = record.text("PathID").filter(paths::existsById);
        Optional<Person> person = record.text("EmployeeEmail").flatMap(directory::personOf);
        Optional<LocalDate> assignedDate = record.date("AssignedDate");
        if (assignmentId.isEmpty() || pathId.isEmpty() || person.isEmpty() || assignedDate.isEmpty()) {
            return ImportOutcome.SKIPPED;
        }
        if (assignments.existsById(assignmentId.get()) || assignments.existsByPersonIdAndPathId(person.get().personId(), pathId.get())) {
            return ImportOutcome.UNCHANGED;
        }
        assignments.save(new PathAssignment(assignmentId.get(), person.get().personId(), pathId.get(), assignedDate.get(),
                record.date("TargetDate").orElse(null), clock.instant()));
        return ImportOutcome.APPLIED;
    }
}
