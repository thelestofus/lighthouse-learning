package com.lighthouse.learning.assignment;

import java.util.List;
import java.util.UUID;

public record BulkAssignmentResult(List<AssignmentView> created, List<UUID> skippedPersonIds) {
}
