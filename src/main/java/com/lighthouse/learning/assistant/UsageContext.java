package com.lighthouse.learning.assistant;

record UsageContext(String role, String questionPreview, String policyModel, int promptRevision, int policyRevision) {
}
