package com.lighthouse.learning.request;

import com.lighthouse.learning.catalog.CourseService;
import com.lighthouse.learning.catalog.CourseView;
import com.lighthouse.learning.dataset.DatasetBatch;
import com.lighthouse.learning.dataset.DatasetImporter;
import com.lighthouse.learning.dataset.DatasetRecord;
import com.lighthouse.learning.dataset.ImportOutcome;
import com.lighthouse.learning.dataset.ImportTally;
import com.lighthouse.learning.people.PeopleDirectory;
import com.lighthouse.learning.people.Person;
import com.lighthouse.learning.platform.audit.AuditService;
import com.lighthouse.learning.platform.logging.OperationLog;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@Slf4j
class RequestsImporter implements DatasetImporter {

    private final TrainingRequestRepository requests;
    private final PeopleDirectory directory;
    private final CourseService courses;
    private final RequestWorkflow workflow;
    private final AuditService audit;

    @Override
    public String datasetType() {
        return "TRAINING_REQUESTS";
    }

    @Override
    public void apply(DatasetBatch batch) {
        OperationLog operation = OperationLog.start(log, "request.import");
        ImportTally tally = new ImportTally();
        batch.records().forEach(record -> tally.add(importOne(record, !batch.initialLoad())));
        tally.report(operation, audit, datasetType());
    }

    private ImportOutcome importOne(DatasetRecord record, boolean notify) {
        Optional<String> requestId = record.text("RequestID");
        if (requestId.isEmpty()) {
            return ImportOutcome.SKIPPED;
        }
        if (requests.existsById(requestId.get())) {
            return ImportOutcome.UNCHANGED;
        }
        Optional<NewRequest> newRequest = toNewRequest(requestId.get(), record);
        newRequest.ifPresent(request -> workflow.open(request, notify));
        return newRequest.isPresent() ? ImportOutcome.APPLIED : ImportOutcome.SKIPPED;
    }

    private Optional<NewRequest> toNewRequest(String requestId, DatasetRecord record) {
        Optional<Person> requester = record.text("EmployeeEmail").flatMap(directory::personOf);
        Optional<CourseView> course = record.text("CourseID").flatMap(courses::find);
        if (requester.isEmpty() || course.isEmpty()) {
            return Optional.empty();
        }
        try {
            Optional<LocalDate> requestDate = record.text("RequestDate").map(LocalDate::parse);
            BigDecimal cost = record.text("CostEUR").map(BigDecimal::new).orElse(course.get().costEur());
            return requestDate.map(date -> new NewRequest(requestId, requester.get(), course.get().id(), null, cost,
                    record.text("Justification").orElse(""), date));
        } catch (DateTimeParseException | NumberFormatException exception) {
            return Optional.empty();
        }
    }
}
