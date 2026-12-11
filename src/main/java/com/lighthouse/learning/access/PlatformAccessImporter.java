package com.lighthouse.learning.access;

import com.lighthouse.learning.dataset.DatasetBatch;
import com.lighthouse.learning.dataset.DatasetImporter;
import com.lighthouse.learning.dataset.DatasetRecord;
import com.lighthouse.learning.dataset.ImportOutcome;
import com.lighthouse.learning.dataset.ImportTally;
import com.lighthouse.learning.people.PeopleDirectory;
import com.lighthouse.learning.people.Person;
import com.lighthouse.learning.platform.audit.AuditService;
import com.lighthouse.learning.platform.logging.OperationLog;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@Slf4j
class PlatformAccessImporter implements DatasetImporter {

    private final PlatformAccessRepository accesses;
    private final PeopleDirectory directory;
    private final AuditService audit;

    @Override
    public String datasetType() {
        return "PLATFORM_ACCESS";
    }

    @Override
    public void apply(DatasetBatch batch) {
        OperationLog operation = OperationLog.start(log, "access.import");
        ImportTally tally = new ImportTally();
        batch.records().forEach(record -> tally.add(importOne(record)));
        tally.report(operation, audit, datasetType());
    }

    private ImportOutcome importOne(DatasetRecord record) {
        Optional<String> accessId = record.text("AccessID");
        Optional<Person> person = record.text("EmployeeEmail").flatMap(directory::personOf);
        Optional<String> platform = record.text("Provider");
        Optional<PlatformAccessState> state = record.text("State").flatMap(PlatformAccessState::parse);
        if (accessId.isEmpty() || person.isEmpty() || platform.isEmpty() || state.isEmpty()) {
            return ImportOutcome.SKIPPED;
        }
        if (accesses.existsById(accessId.get()) || accesses.existsByPersonIdAndPlatform(person.get().personId(), platform.get())) {
            return ImportOutcome.UNCHANGED;
        }
        accesses.save(new PlatformAccess(accessId.get(), person.get().personId(), platform.get(), state.get(),
                record.date("RenewalDate").orElse(null)));
        return ImportOutcome.APPLIED;
    }
}
