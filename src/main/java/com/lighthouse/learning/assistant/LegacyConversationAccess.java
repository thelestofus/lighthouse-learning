package com.lighthouse.learning.assistant;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class LegacyConversationAccess {
    private final JdbcClient jdbc;

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void bindBeforeRoleChange(String email, String previousRole) {
        jdbc.sql("""
                UPDATE learning.assistant_conversation c SET owner_role = ?
                FROM learning.person_directory p WHERE p.person_id = c.owner_person_id
                AND p.email_key = lower(?) AND c.owner_role IS NULL
                """).params(previousRole, email).update();
    }
}
