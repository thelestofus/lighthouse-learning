package com.lighthouse.learning.support;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;

import org.junit.jupiter.api.BeforeEach;
import org.springframework.amqp.rabbit.core.RabbitAdmin;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.rabbitmq.RabbitMQContainer;

@SpringBootTest(properties = {"lighthouse.messaging.retry-delay=1s", "lighthouse.storage.access-key-id=test-access-key",
        "lighthouse.storage.secret-access-key=test-secret-key", "lighthouse.integrations.client-secret=test-client-secret",
        "lighthouse.ai.prices=gpt-mini=0.25:0.025:2,gpt-test=1.25:0.125:10"})
@Import(TestStorageConfiguration.class)
@AutoConfigureMockMvc
public abstract class AbstractIntegrationTest {

    @ServiceConnection
    protected static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:17");

    @ServiceConnection
    protected static final RabbitMQContainer RABBIT = new RabbitMQContainer("rabbitmq:4.4.1-alpine");

    protected static final StubServices STUBS = StubServices.INSTANCE;

    static {
        POSTGRES.start();
        RABBIT.start();
    }

    @DynamicPropertySource
    static void stubbedServices(DynamicPropertyRegistry registry) {
        registry.add("lighthouse.security.issuer", STUBS::issuer);
        registry.add("lighthouse.integrations.base-url", STUBS::baseUrl);
        registry.add("lighthouse.compliance.base-url", STUBS::baseUrl);
    }

    @Autowired
    protected MockMvc mockMvc;

    @Autowired
    protected JdbcTemplate jdbc;

    @Autowired
    protected RabbitTemplate rabbit;

    @Autowired
    protected RabbitAdmin admin;

    @Autowired
    protected InMemoryEvidenceStorage storage;

    @BeforeEach
    void resetState() {
        jdbc.execute("TRUNCATE learning.notification, learning.notification_digest_item, learning.person_directory, learning.processed_event, "
                + "learning.outbox_event, learning.audit_event, learning.approval_decision, learning.training_request, "
                + "learning.approver, learning.idempotency_key, learning.course, learning.certification, learning.assignment, "
                + "learning.path_assignment, learning.learning_path_module, learning.learning_path, learning.module_completion, "
                + "learning.platform_access, learning.reminder_recipient, learning.reminder, "
                + "learning.assistant_turn, learning.assistant_conversation, learning.assistant_usage");
        jdbc.update("DELETE FROM learning.ai_prompt WHERE revision > 1");
        jdbc.update("UPDATE learning.notification_settings SET transition_frequency = 'IMMEDIATE', changed_by = NULL, "
                + "changed_at = NULL");
        STUBS.reset();
        storage.clear();
        admin.purgeQueue("learning.compliance-events", false);
        admin.purgeQueue("learning.compliance-events.dlq", false);
        admin.purgeQueue("learning.compliance-events.retry", false);
    }

    protected int count(String table) {
        Integer total = jdbc.queryForObject("SELECT count(*) FROM learning." + table, Integer.class);
        return total == null ? 0 : total;
    }

    protected static RequestPostProcessor asUser(String email, String role) {
        return jwt()
                .jwt(token -> token.subject("subject-" + email).claim("preferred_username", email).claim("email", email))
                .authorities(new SimpleGrantedAuthority(role));
    }
}
