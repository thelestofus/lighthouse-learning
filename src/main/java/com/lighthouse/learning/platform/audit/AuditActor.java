package com.lighthouse.learning.platform.audit;

import com.lighthouse.learning.platform.security.AuthenticatedUser;

record AuditActor(String subject, String username, String role) {

    static final AuditActor SYSTEM = new AuditActor("system", "learning", "SYSTEM");

    static AuditActor of(AuthenticatedUser user) {
        return new AuditActor(user.subject(), user.username(), user.role().name());
    }
}
