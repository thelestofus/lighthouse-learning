package com.lighthouse.learning.request;

import java.time.Instant;
import java.util.UUID;

record DecisionInput(DecisionKind kind, UUID deciderPersonId, String comment, Instant decidedAt, String approvalId) {
}
