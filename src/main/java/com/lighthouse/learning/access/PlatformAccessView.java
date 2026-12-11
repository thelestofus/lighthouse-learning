package com.lighthouse.learning.access;

import java.time.LocalDate;

public record PlatformAccessView(String platform, PlatformAccessState state, LocalDate renewalDate) {
}
