package com.lighthouse.learning.access;

import java.util.List;
import java.util.UUID;

public record PersonAccessView(UUID personId, List<PlatformAccessView> platforms) {
}
