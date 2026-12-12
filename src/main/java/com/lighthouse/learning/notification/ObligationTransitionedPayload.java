package com.lighthouse.learning.notification;

import java.util.UUID;

record ObligationTransitionedPayload(UUID runId, UUID personId, String courseId, String from, String to, String deadline) {
}
