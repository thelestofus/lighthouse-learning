package com.lighthouse.learning.admin;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.RETURNS_DEEP_STUBS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;

import com.lighthouse.learning.platform.security.CurrentUser;
import com.lighthouse.learning.platform.web.ApiException;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.simple.JdbcClient;
import tools.jackson.databind.json.JsonMapper;

class AiPoliciesTest {
    private final JdbcClient jdbc = mock();
    private final AiPolicies policies = new AiPolicies(jdbc, JsonMapper.builder().build(), mock(CurrentUser.class), "default");

    @Test
    void refusesActionToolsTheRoleCannotPerform() {
        assertThatThrownBy(() -> policies.publish("finance", 1, policy("decide_certification")))
                .isInstanceOf(ApiException.class)
                .hasMessage("Unknown model, skill or MCP tool for this role.");
        assertThatThrownBy(() -> policies.publish("employee", 1, policy("decide_request")))
                .isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> policies.publish("finance", 1, policy("enrol_course")))
                .isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> policies.publish("training", 1, policy("send_reminder")))
                .isInstanceOf(ApiException.class);
        verifyNoInteractions(jdbc);
    }

    @Test
    void acceptsActionToolsOfTheRoleAndReachesTheRevisionCheck() {
        AiPolicies stubbed = new AiPolicies(mock(JdbcClient.class, RETURNS_DEEP_STUBS), JsonMapper.builder().build(), mock(CurrentUser.class, RETURNS_DEEP_STUBS), "default");
        assertThatThrownBy(() -> stubbed.publish("manager", 1, policy("run_sql", "decide_request", "send_reminder", "accept_recommendations", "enrol_course")))
                .isInstanceOf(ApiException.class)
                .hasMessage("Reload the published policy before saving.");
    }

    private static AiPolicy policy(String... tools) {
        return new AiPolicy(true, Set.of(), "default", "", Set.of(tools));
    }
}
