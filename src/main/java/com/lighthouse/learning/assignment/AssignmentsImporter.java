package com.lighthouse.learning.assignment;

import com.lighthouse.learning.catalog.CourseService;
import com.lighthouse.learning.dataset.DatasetBatch;
import com.lighthouse.learning.dataset.DatasetImporter;
import com.lighthouse.learning.dataset.DatasetRecord;
import com.lighthouse.learning.dataset.ImportOutcome;
import com.lighthouse.learning.dataset.ImportTally;
import com.lighthouse.learning.people.PeopleDirectory;
import com.lighthouse.learning.people.Person;
import com.lighthouse.learning.platform.audit.AuditService;
import com.lighthouse.learning.platform.logging.OperationLog;
import java.time.LocalDate;
import java.util.Locale;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@Slf4j
class AssignmentsImporter implements DatasetImporter {

    private final AssignmentRepository assignments;
    private final PeopleDirectory directory;
    private final CourseService courses;
    private final AssignmentWorkflow workflow;
    private final AuditService audit;

    @Override
    public String datasetType() {
        return "TRAINING_ASSIGNMENTS";
    }

    @Override
    public void apply(DatasetBatch batch) {
        OperationLog operation = OperationLog.start(log, "assignment.import");
        ImportTally tally = new ImportTally();
        batch.records().forEach(record -> tally.add(importOne(record, !batch.initialLoad())));
        tally.report(operation, audit, datasetType());
    }

    private ImportOutcome importOne(DatasetRecord record, boolean notify) {
        Optional<String> assignmentId = record.text("AssignmentID");
        if (assignmentId.isEmpty()) {
            return ImportOutcome.SKIPPED;
        }
        if (assignments.existsById(assignmentId.get())) {
            return ImportOutcome.UNCHANGED;
        }
        Optional<NewAssignment> newAssignment = toNewAssignment(assignmentId.get(), record);
        if (newAssignment.isEmpty()) {
            return ImportOutcome.SKIPPED;
        }
        NewAssignment assignment = newAssignment.get();
        if (assignments.existsByPersonIdAndCourseIdAndType(assignment.personId(), assignment.courseId(), assignment.type())) {
            return ImportOutcome.UNCHANGED;
        }
        workflow.create(assignment, notify);
        return ImportOutcome.APPLIED;
    }

    private Optional<NewAssignment> toNewAssignment(String assignmentId, DatasetRecord record) {
        Optional<Person> person = record.text("EmployeeEmail").flatMap(directory::personOf);
        Optional<String> courseId = record.text("CourseID").filter(id -> courses.find(id).isPresent());
        Optional<AssignmentType> type = record.text("Type").flatMap(AssignmentsImporter::typeOf);
        Optional<LocalDate> assignedDate = record.date("AssignedDate");
        Optional<LocalDate> targetDate = record.date("TargetDate");
        boolean missingTarget = type.filter(found -> found == AssignmentType.MANDATORY).isPresent() && targetDate.isEmpty();
        if (person.isEmpty() || courseId.isEmpty() || type.isEmpty() || assignedDate.isEmpty() || missingTarget) {
            return Optional.empty();
        }
        return Optional.of(new NewAssignment(assignmentId, person.get().personId(), courseId.get(), type.get(), null,
                assignedDate.get(), targetDate.orElse(null)));
    }

    private static Optional<AssignmentType> typeOf(String label) {
        return switch (label.toLowerCase(Locale.ROOT)) {
            case "mandatory" -> Optional.of(AssignmentType.MANDATORY);
            case "recommendation", "recommended" -> Optional.of(AssignmentType.RECOMMENDED);
            default -> Optional.empty();
        };
    }
}
