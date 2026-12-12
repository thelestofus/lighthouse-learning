package com.lighthouse.learning.admin;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.lighthouse.learning.assistant.LegacyConversationAccess;
import com.lighthouse.learning.platform.audit.AuditService;
import com.lighthouse.learning.platform.security.AuthenticatedUser;
import com.lighthouse.learning.platform.security.CurrentUser;
import com.lighthouse.learning.platform.security.LighthouseRole;
import com.lighthouse.learning.platform.web.ApiException;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;

class AdminUsersTest {
    private final UUID caller = UUID.randomUUID();
    private final UUID target = UUID.randomUUID();
    private final RealmDirectory directory = mock();
    private final CurrentUser actor = mock();
    private final LegacyConversationAccess legacy = mock();
    private final AdminUsers users = new AdminUsers(directory, actor, mock(AuditService.class), legacy, mock(JdbcTemplate.class));
    private final RealmDirectory.RoleMapping admin = new RealmDirectory.RoleMapping("a", "admin");
    private final RealmDirectory.RoleMapping manager = new RealmDirectory.RoleMapping("m", "manager");

    @BeforeEach
    void activeAdmin() {
        when(actor.require()).thenReturn(new AuthenticatedUser(caller.toString(), "operator", "operator@example.invalid", LighthouseRole.ADMIN));
        when(directory.find(caller)).thenReturn(new RealmDirectory.Account(caller, "operator", "operator@example.invalid", true, null));
        when(directory.roles(caller, true)).thenReturn(List.of(admin));
    }

    @Test
    void preventsSelfDemotionOrDeactivation() {
        assertThatThrownBy(() -> users.update(caller, new AdminUsers.Change("employee", false)))
                .isInstanceOf(ApiException.class);
        verify(directory, never()).setEnabled(caller, false);
    }

    @Test
    void rechecksTheActorBeforeAllowingAnotherAdminToBeRemoved() {
        when(directory.roles(caller, true)).thenReturn(List.of(manager));
        assertThatThrownBy(() -> users.update(target, new AdminUsers.Change("employee", false)))
                .isInstanceOf(AccessDeniedException.class);
        verify(directory, never()).find(target);
    }

    @Test
    void preservesAnInheritedRole() {
        when(directory.find(target)).thenReturn(new RealmDirectory.Account(target, "user", "user@example.invalid", true, null));
        when(directory.roles(target, false)).thenReturn(List.of());
        when(directory.roles(target, true)).thenReturn(List.of(manager));
        assertThatThrownBy(() -> users.update(target, new AdminUsers.Change("employee", true)))
                .isInstanceOf(ApiException.class);
        verify(directory, never()).setRole(target, "employee", List.of());
    }
}
