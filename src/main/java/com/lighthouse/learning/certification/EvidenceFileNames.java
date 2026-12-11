package com.lighthouse.learning.certification;

final class EvidenceFileNames {

    static final String DEFAULT = "evidence";
    private static final int MAX_LENGTH = 100;

    private EvidenceFileNames() {
    }

    static String sanitize(String originalName) {
        if (originalName == null) {
            return DEFAULT;
        }
        String lastSegment = originalName.substring(Math.max(originalName.lastIndexOf('/'), originalName.lastIndexOf('\\')) + 1);
        String cleaned = lastSegment.replaceAll("[^A-Za-z0-9._-]", "_").replaceAll("^\\.+", "");
        String bounded = cleaned.length() > MAX_LENGTH ? cleaned.substring(0, MAX_LENGTH) : cleaned;
        return bounded.isBlank() ? DEFAULT : bounded;
    }
}
