package com.lighthouse.learning.catalog;

import com.lighthouse.learning.dataset.DatasetBatch;
import com.lighthouse.learning.dataset.DatasetImporter;
import com.lighthouse.learning.dataset.DatasetRecord;
import com.lighthouse.learning.platform.audit.AuditService;
import com.lighthouse.learning.platform.logging.OperationLog;
import jakarta.validation.Validator;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@Slf4j
class CatalogueImporter implements DatasetImporter {

    private static final Set<String> TRUE_VALUES = Set.of("true", "yes", "y", "1", "si");

    private static final int DURATION_SCALE = 6;

    private final CourseRepository courses;
    private final Validator validator;
    private final AuditService audit;

    @Override
    public String datasetType() {
        return "TRAINING_CATALOGUE";
    }

    @Override
    public void apply(DatasetBatch batch) {
        OperationLog operation = OperationLog.start(log, "catalog.import");
        int applied = 0;
        Map<String, Integer> rejections = new TreeMap<>();
        for (DatasetRecord record : batch.records()) {
            Optional<String> reason = upsert(record);
            if (reason.isPresent()) {
                rejections.merge(reason.get(), 1, Integer::sum);
            } else {
                applied++;
            }
        }
        int rejected = rejections.values().stream().mapToInt(Integer::intValue).sum();
        audit.recordSystem("catalog.import", "dataset", datasetType(), "success", auditDetails(applied, rejections));
        operation.success(Map.of("datasetType", datasetType(), "count", applied, "recordsRejected", rejected));
    }

    private static Map<String, String> auditDetails(int applied, Map<String, Integer> rejections) {
        Map<String, String> details = new TreeMap<>();
        details.put("applied", String.valueOf(applied));
        rejections.forEach((reason, count) -> details.put("rejected_" + reason, String.valueOf(count)));
        return details;
    }

    private Optional<String> upsert(DatasetRecord record) {
        Optional<String> courseId = record.text("CourseID");
        if (courseId.isEmpty()) {
            return Optional.of("missing_course_id");
        }
        if (record.text("CostEUR").isEmpty()) {
            return Optional.of("missing_cost");
        }
        Optional<CourseCommand> command = toCommand(courseId.get(), record);
        if (command.isEmpty() || !validator.validate(command.get()).isEmpty()) {
            return Optional.of("invalid_row");
        }
        courses.findById(courseId.get()).ifPresentOrElse(
                existing -> existing.refreshFromCatalogue(command.get()),
                () -> courses.save(Course.create(courseId.get(), command.get())));
        return Optional.empty();
    }

    private Optional<CourseCommand> toCommand(String courseId, DatasetRecord record) {
        try {
            return Optional.of(new CourseCommand(courseId, record.text("Title").orElse(null),
                    record.text("Provider").orElse(null), record.text("ProviderContentID").orElse(null),
                    record.text("Category").orElse(null), decimal(record, "DurationHours").map(CatalogueImporter::toDurationScale).orElse(null),
                    decimal(record, "CostEUR").orElse(null), isActive(record), record.text("ExternalURL").orElse(null), null, null));
        } catch (NumberFormatException exception) {
            return Optional.empty();
        }
    }

    private static Optional<BigDecimal> decimal(DatasetRecord record, String column) {
        return record.text(column).map(BigDecimal::new);
    }

    private static BigDecimal toDurationScale(BigDecimal duration) {
        return duration.setScale(DURATION_SCALE, RoundingMode.HALF_UP);
    }

    private static boolean isActive(DatasetRecord record) {
        return record.text("Active").map(value -> TRUE_VALUES.contains(value.toLowerCase(Locale.ROOT))).orElse(false);
    }
}
