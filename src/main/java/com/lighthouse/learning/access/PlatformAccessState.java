package com.lighthouse.learning.access;

import java.util.Locale;
import java.util.Optional;

public enum PlatformAccessState {
    ACTIVE,
    INACTIVE,
    UNKNOWN;

    static Optional<PlatformAccessState> parse(String label) {
        return switch (label.toLowerCase(Locale.ROOT)) {
            case "active" -> Optional.of(ACTIVE);
            case "inactive" -> Optional.of(INACTIVE);
            default -> Optional.empty();
        };
    }
}
