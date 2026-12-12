package com.lighthouse.learning.admin;

import com.lighthouse.learning.assistant.LegacyConversationAccess;
import com.lighthouse.learning.platform.audit.AuditService;
import com.lighthouse.learning.platform.security.CurrentUser;
import com.lighthouse.learning.platform.security.LighthouseRole;
import com.lighthouse.learning.platform.web.ApiException;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
class AdminUsers {
    static final int PAGE_SIZE = 20;
    private final RealmDirectory directory;
    private final CurrentUser actor;
    private final AuditService audit;
    private final LegacyConversationAccess legacy;
    private final JdbcTemplate jdbc;

    record User(UUID id, String username, String email, boolean enabled, List<String> roles, boolean self) {
    }

    record NewAccount(@NotBlank @Size(max = 100) String username, @NotBlank @Email @Size(max = 254) String email,
            @NotBlank @Size(max = 100) String firstName, @NotBlank @Size(max = 100) String lastName,
            @NotBlank @Size(min = 12, max = 256) String temporaryPassword, @NotBlank String role) {
        @Override public String toString() { return "NewAccount"; }
    }

    record Change(@NotBlank String role, @NotNull Boolean enabled) {
    }

    record Page(List<User> users, boolean hasNext) {
    }

    Page list(int offset, String search) {
        List<RealmDirectory.Account> accounts = directory.list(offset, search);
        List<User> users = accounts.stream().filter(a -> a.serviceAccountClientId() == null)
                .filter(a -> !a.username().startsWith("service-account-")).map(this::view).toList();
        return new Page(users, accounts.size() == PAGE_SIZE);
    }

    @Transactional
    User create(NewAccount input) {
        requireRole(input.role());
        lockAndCheckAdmin();
        UUID id = directory.create(input);
        directory.setRole(id, input.role(), List.of());
        directory.setEnabled(id, true);
        return recorded(id, "ACCOUNT_CREATED");
    }

    @Transactional
    User update(UUID id, Change change) {
        requireRole(change.role());
        lockAndCheckAdmin();
        if (id.toString().equals(actor.require().subject())) throw ApiException.conflict("Use another admin to change your own access.");
        RealmDirectory.Account target = directory.find(id);
        List<RealmDirectory.RoleMapping> direct = directory.roles(id, false);
        if (!direct.containsAll(directory.roles(id, true))) throw ApiException.conflict("This role is inherited from the identity provider.");
        if (direct.size() != 1 || !direct.getFirst().name().equals(change.role())) {
            if (target.email() != null) {
                legacy.bindBeforeRoleChange(target.email(), direct.size() == 1 ? direct.getFirst().name() : "unassigned");
            }
        }
        if (target.enabled() && !change.enabled()) directory.setEnabled(id, false);
        directory.setRole(id, change.role(), direct);
        if (!directory.roles(id, true).stream().map(RealmDirectory.RoleMapping::name).toList().equals(List.of(change.role()))) {
            throw ApiException.conflict("Review inherited roles in the identity provider.");
        }
        if (!target.enabled() && change.enabled()) directory.setEnabled(id, true);
        directory.logout(id);
        return recorded(id, "ACCOUNT_UPDATED");
    }

    private void lockAndCheckAdmin() {
        jdbc.execute("SELECT pg_advisory_xact_lock(587216430)");
        UUID id = UUID.fromString(actor.require().subject());
        User current = view(directory.find(id));
        if (!current.enabled() || !current.roles().equals(List.of("admin"))) throw new AccessDeniedException("Admin access has expired.");
    }

    private User recorded(UUID id, String action) {
        User user = view(directory.find(id));
        audit.record(actor.require(), action, "USER", id.toString(), "success",
                Map.of("roles", String.join(",", user.roles()), "enabled", String.valueOf(user.enabled())));
        return user;
    }

    private User view(RealmDirectory.Account account) {
        return new User(account.id(), account.username(), account.email(), account.enabled(),
                directory.roles(account.id(), true).stream().map(RealmDirectory.RoleMapping::name).sorted().toList(),
                account.id().toString().equals(actor.require().subject()));
    }

    private static void requireRole(String role) {
        if (LighthouseRole.fromClaim(role).isEmpty()) throw ApiException.badRequest("Unknown application role.");
    }
}
