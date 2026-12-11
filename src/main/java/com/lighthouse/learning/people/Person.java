package com.lighthouse.learning.people;

import java.util.UUID;

public record Person(UUID personId, String emailKey, String displayName, boolean active, String category,
        String primaryBu, UUID managerPersonId) {
}
