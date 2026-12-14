package com.lighthouse.learning.admin;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.RETURNS_DEEP_STUBS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;

import com.lighthouse.learning.platform.security.CurrentUser;
import com.lighthouse.learning.platform.web.ApiException;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.simple.JdbcClient;
import tools.jackson.databind.json.JsonMapper;

class AiPoliciesTest {
    private final JdbcClient jdbc = mock();
    private final JsonMapper mapper = JsonMapper.builder().build();
    private final AiPolicies policies = new AiPolicies(jdbc, mapper, mock(CurrentUser.class), "default");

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
        assertThatThrownBy(() -> policies.publish("manager", 1, policy("update_course")))
                .isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> policies.publish("employee", 1, policy("assign_course")))
                .isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> policies.publish("finance", 1, policy("request_training")))
                .isInstanceOf(ApiException.class);
        verifyNoInteractions(jdbc);
    }

    @Test
    void offersEachRoleTheActionsItsLighthouseEndpointsAllow() {
        AiPolicies stubbed = new AiPolicies(mock(JdbcClient.class, RETURNS_DEEP_STUBS), mapper, mock(CurrentUser.class), "default");
        assertThat(stubbed.editor("employee").tools()).containsExactly("list_views", "describe_view", "run_sql", "build_chart", "build_report",
                "get_evidence", "accept_recommendations", "enrol_course", "request_training", "register_certification", "mark_notifications_read");
        assertThat(stubbed.editor("finance").tools()).containsExactly("list_views", "describe_view", "run_sql", "build_chart", "build_report",
                "get_evidence", "decide_request", "mark_notifications_read");
        assertThat(stubbed.editor("training").tools()).contains("get_person_kpis", "create_path", "create_course", "update_course",
                "deactivate_course", "assign_course", "update_notification_settings", "set_approvers", "get_ifcam_sync",
                "run_ifcam_sync", "review_certification_files").doesNotContain("send_reminder");
        assertThat(stubbed.editor("manager").tools()).contains("assign_course", "send_reminder").doesNotContain("update_course",
                "set_approvers", "get_person_kpis", "create_path", "get_ifcam_sync", "run_ifcam_sync", "review_certification_files");
    }

    @Test
    void acceptsActionToolsOfTheRoleAndReachesTheRevisionCheck() {
        AiPolicies stubbed = new AiPolicies(mock(JdbcClient.class, RETURNS_DEEP_STUBS), mapper, mock(CurrentUser.class, RETURNS_DEEP_STUBS), "default");
        assertThatThrownBy(() -> stubbed.publish("manager", 1, policy("run_sql", "decide_request", "send_reminder", "accept_recommendations", "enrol_course")))
                .isInstanceOf(ApiException.class)
                .hasMessage("Reload the published policy before saving.");
    }

    @Test
    void offersAutoNextToTheBuiltInModels() {
        AiPolicies stubbed = new AiPolicies(mock(JdbcClient.class, RETURNS_DEEP_STUBS), mapper, mock(CurrentUser.class), "gpt-test, auto");
        assertThat(stubbed.editor("employee").models()).containsExactly("default", "deterministic", "auto", "gpt-test");
    }

    @Test
    void refusesAnUnknownPromptSection() {
        AiPolicy unknown = new AiPolicy(true, Set.of(), "auto", "", Set.of("run_sql"), Map.of("identity", "Be brief.", "persona", "x"));
        assertThatThrownBy(() -> policies.publish("employee", 1, unknown))
                .isInstanceOf(ApiException.class)
                .hasMessage("Unknown prompt section.");
        verifyNoInteractions(jdbc);
    }

    @Test
    void readsAStoredPolicyWithoutSectionsAsEmptyAndWritesItBackUnchanged() {
        String stored = "{\"enabled\":true,\"skills\":[],\"model\":\"default\",\"prompt\":\"\",\"tools\":[\"run_sql\"]}";

        AiPolicy policy = mapper.readValue(stored, AiPolicy.class);

        assertThat(policy.sections()).isEmpty();
        String written = mapper.writeValueAsString(policy);
        assertThat(mapper.readTree(written)).isEqualTo(mapper.readTree(stored));
        assertThat(written).doesNotContain("sections");
    }

    @Test
    void keepsSectionsThroughAStoredRoundTrip() {
        AiPolicy policy = new AiPolicy(true, Set.of(), "auto", "", Set.of("run_sql"), Map.of("identity", "You are Lighthouse."));

        AiPolicy read = mapper.readValue(mapper.writeValueAsString(policy), AiPolicy.class);

        assertThat(read).isEqualTo(policy);
        assertThat(read.sections()).containsExactly(Map.entry("identity", "You are Lighthouse."));
    }

    private static AiPolicy policy(String... tools) {
        return new AiPolicy(true, Set.of(), "default", "", Set.of(tools), Map.of());
    }
}
