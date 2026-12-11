package com.lighthouse.learning.request;

import com.lighthouse.learning.dataset.DatasetBatch;
import com.lighthouse.learning.dataset.DatasetImporter;
import com.lighthouse.learning.dataset.DatasetRecord;
import com.lighthouse.learning.dataset.ImportOutcome;
import com.lighthouse.learning.dataset.ImportTally;
import com.lighthouse.learning.platform.audit.AuditService;
import com.lighthouse.learning.platform.logging.OperationLog;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.format.DateTimeParseException;
import java.util.Comparator;
import java.util.Locale;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@Slf4j
class ApprovalsImporter implements DatasetImporter {

    private final TrainingRequestRepository requests;
    private final ApprovalDecisionRepository decisions;
    private final RequestWorkflow workflow;
    private final AuditService audit;
    private final Clock clock;

    @Override
    public String datasetType() {
        return "TRAINING_APPROVALS";
    }

    @Override
    public void apply(DatasetBatch batch) {
        OperationLog operation = OperationLog.start(log, "approval.import");
        ImportTally tally = new ImportTally();
        batch.records().stream()
                .sorted(Comparator.comparingInt(ApprovalsImporter::sequenceOf))
                .forEach(record -> tally.add(replay(record, !batch.initialLoad())));
        tally.report(operation, audit, datasetType());
    }

    private ImportOutcome replay(DatasetRecord record, boolean notify) {
        Optional<TrainingRequest> request = record.text("RequestID").flatMap(requests::findById);
        Optional<RequestStage> stage = record.text("Role").flatMap(RequestStage::parse);
        Optional<DecisionKind> kind = record.text("Decision").flatMap(ApprovalsImporter::kindOf);
        Optional<String> approvalId = record.text("ApprovalID");
        if (request.isEmpty() || stage.isEmpty() || kind.isEmpty() || approvalId.isEmpty() || sequenceOf(record) == Integer.MAX_VALUE) {
            return ImportOutcome.SKIPPED;
        }
        if (decisions.existsByApprovalId(approvalId.get())) {
            return ImportOutcome.UNCHANGED;
        }
        if (!request.get().isPending() || request.get().getStage() != stage.get()) {
            return ImportOutcome.SKIPPED;
        }
        workflow.decide(request.get(), new DecisionInput(kind.get(), null, null, decidedAt(record), approvalId.get()), notify);
        return ImportOutcome.APPLIED;
    }

    private Instant decidedAt(DatasetRecord record) {
        try {
            return record.text("DecisionDate").map(LocalDate::parse).map(date -> date.atStartOfDay().toInstant(ZoneOffset.UTC))
                    .orElseGet(clock::instant);
        } catch (DateTimeParseException exception) {
            return clock.instant();
        }
    }

    private static int sequenceOf(DatasetRecord record) {
        try {
            return record.text("Sequence").map(Integer::parseInt).orElse(Integer.MAX_VALUE);
        } catch (NumberFormatException exception) {
            return Integer.MAX_VALUE;
        }
    }

    private static Optional<DecisionKind> kindOf(String label) {
        String normalized = label.toUpperCase(Locale.ROOT);
        if (normalized.startsWith("APPROV")) {
            return Optional.of(DecisionKind.APPROVE);
        }
        return normalized.startsWith("REJECT") ? Optional.of(DecisionKind.REJECT) : Optional.empty();
    }
}
