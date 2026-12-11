package com.lighthouse.learning.support;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;

import org.junit.jupiter.api.BeforeEach;
import org.springframework.amqp.rabbit.core.RabbitAdmin;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.rabbitmq.RabbitMQContainer;

@SpringBootTest(properties = "lighthouse.messaging.retry-delay=1s")
@AutoConfigureMockMvc
public abstract class AbstractIntegrationTest {

    @ServiceConnection
    protected static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:17");

    @ServiceConnection
    protected static final RabbitMQContainer RABBIT = new RabbitMQContainer("rabbitmq:4.4.1-alpine");

    static {
        POSTGRES.start();
        RABBIT.start();
    }

    @Autowired
    protected MockMvc mockMvc;

    @Autowired
    protected JdbcTemplate jdbc;

    @Autowired
    protected RabbitTemplate rabbit;

    @Autowired
    protected RabbitAdmin admin;

    @BeforeEach
    void resetState() {
        jdbc.execute("TRUNCATE learning.notification, learning.person_directory, learning.processed_event, "
                + "learning.outbox_event, learning.audit_event, learning.approval_decision, learning.training_request, "
                + "learning.approver, learning.idempotency_key, learning.course");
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
