package com.lighthouse.learning.platform.audit;

import java.util.Map;

record AuditEntry(String action, String targetType, String targetId, String outcome, Map<String, String> details) {
}
