package com.lighthouse.learning.platform.messaging;

import static org.assertj.core.api.Assertions.assertThat;

import com.lighthouse.learning.support.AbstractIntegrationTest;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

class OutboxPurgerIntegrationTest extends AbstractIntegrationTest {

    @Autowired
    private OutboxPurger purger;

    @Test
    void deletesOnlySentRowsOlderThanTheRetention() {
        UUID oldSent = insert("now() - interval '8 days'");
        UUID recentSent = insert("now() - interval '6 days'");
        UUID unsent = insert(null);

        purger.purgeSent();

        assertThat(jdbc.queryForList("SELECT id FROM learning.outbox_event", UUID.class))
                .containsExactlyInAnyOrder(recentSent, unsent)
                .doesNotContain(oldSent);
    }

    private UUID insert(String sentAt) {
        UUID id = UUID.randomUUID();
        jdbc.update("INSERT INTO learning.outbox_event (id, event_type, payload, correlation_id, created_at, attempts, "
                + "next_attempt_at, sent_at) VALUES (?, 'unrouted.type', '{}', 'corr-12345678', now() - interval '9 days', 0, "
                + "now() + interval '1 day', " + (sentAt == null ? "NULL" : sentAt) + ")", id);
        return id;
    }
}
