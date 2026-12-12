package com.lighthouse.learning.platform.security;

import java.util.Arrays;
import java.util.Optional;

public enum LighthouseRole {
    EMPLOYEE,
    MANAGER,
    TRAINING,
    FINANCE,
    ADMIN;

    public String claimValue() {
        return name().toLowerCase();
    }

    public String authority() {
        return "ROLE_" + name();
    }

    public static Optional<LighthouseRole> fromClaim(String value) {
        return Arrays.stream(values()).filter(role -> role.claimValue().equals(value)).findFirst();
    }

    public static Optional<LighthouseRole> fromAuthority(String authority) {
        return Arrays.stream(values()).filter(role -> role.authority().equals(authority)).findFirst();
    }
}
