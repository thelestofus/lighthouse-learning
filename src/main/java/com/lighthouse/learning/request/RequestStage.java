package com.lighthouse.learning.request;

import com.lighthouse.learning.platform.security.LighthouseRole;
import java.util.Arrays;
import java.util.Optional;

public enum RequestStage {
    MANAGER,
    TRAINING,
    FINANCE;

    public static Optional<RequestStage> forRole(LighthouseRole role) {
        return parse(role.name());
    }

    public static Optional<RequestStage> parse(String label) {
        return Arrays.stream(values()).filter(stage -> stage.name().equalsIgnoreCase(label.strip())).findFirst();
    }

    public Optional<RequestStage> next(boolean paid) {
        return switch (this) {
            case MANAGER -> Optional.of(TRAINING);
            case TRAINING -> paid ? Optional.of(FINANCE) : Optional.empty();
            case FINANCE -> Optional.empty();
        };
    }

    public boolean isAfter(RequestStage other) {
        return compareTo(other) > 0;
    }
}
