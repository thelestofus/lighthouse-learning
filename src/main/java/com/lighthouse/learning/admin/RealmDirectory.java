package com.lighthouse.learning.admin;

import com.lighthouse.learning.platform.http.ClientCredentialsToken;
import com.lighthouse.learning.platform.security.LighthouseRole;
import com.lighthouse.learning.platform.security.SecurityProperties;
import com.lighthouse.learning.platform.web.ApiException;
import java.net.URI;
import java.time.Clock;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpMethod;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

@Component
class RealmDirectory {
    record Account(UUID id, String username, String email, boolean enabled, String serviceAccountClientId) {
    }
    record RoleMapping(String id, String name) {
        boolean applicationRole() {
            return LighthouseRole.fromClaim(name).isPresent();
        }
    }

    private final RestClient client;
    private final ClientCredentialsToken token;
    private final boolean configured;

    RealmDirectory(RestClient tokenRestClient, SecurityProperties security, Clock clock,
            @Value("${lighthouse.directory.issuer:}") String directoryIssuer,
            @Value("${lighthouse.directory.client-secret:}") String secret) {
        String issuer = directoryIssuer.isBlank() ? security.issuer() : directoryIssuer;
        this.configured = !secret.isBlank();
        this.token = new ClientCredentialsToken(tokenRestClient, issuer + "/protocol/openid-connect/token",
                "lighthouse-directory", secret, clock);
        this.client = tokenRestClient.mutate().baseUrl(issuer.replace("/realms/", "/admin/realms/"))
                .requestInterceptor((request, body, execution) -> {
                    request.getHeaders().setBearerAuth(token.bearer());
                    return execution.execute(request, body);
                }).build();
    }

    List<Account> list(int offset, String search) {
        return Arrays.asList(api().get().uri(uri -> uri.path("/users").queryParam("first", offset)
                .queryParam("max", AdminUsers.PAGE_SIZE).queryParam("search", "{search}").build(search))
                .retrieve().body(Account[].class));
    }

    Account find(UUID id) {
        Account account = api().get().uri("/users/{id}", id).retrieve().body(Account.class);
        if (account == null || account.serviceAccountClientId() != null || account.username().startsWith("service-account-")) {
            throw ApiException.notFound("Application user not found.");
        }
        return account;
    }

    List<RoleMapping> roles(UUID id, boolean effective) {
        String path = "/users/{id}/role-mappings/realm" + (effective ? "/composite" : "");
        return Arrays.stream(api().get().uri(path, id).retrieve().body(RoleMapping[].class))
                .filter(RoleMapping::applicationRole).toList();
    }

    UUID create(AdminUsers.NewAccount account) {
        URI location = api().post().uri("/users").body(Map.of("username", account.username(), "email", account.email(),
                "firstName", account.firstName(), "lastName", account.lastName(), "enabled", false,
                "credentials", List.of(Map.of("type", "password", "value", account.temporaryPassword(), "temporary", true))))
                .retrieve().toBodilessEntity().getHeaders().getLocation();
        if (location == null) throw ApiException.badGateway("directory-error", "Missing account identifier.");
        String path = location.getPath();
        return UUID.fromString(path.substring(path.lastIndexOf('/') + 1));
    }

    void setEnabled(UUID id, boolean enabled) {
        api().put().uri("/users/{id}", id).body(Map.of("enabled", enabled)).retrieve().toBodilessEntity();
    }

    void setRole(UUID id, String role, List<RoleMapping> current) {
        if (current.stream().noneMatch(r -> r.name().equals(role))) {
            RoleMapping next = api().get().uri("/roles/{role}", role).retrieve().body(RoleMapping.class);
            api().post().uri("/users/{id}/role-mappings/realm", id).body(List.of(next)).retrieve().toBodilessEntity();
        }
        List<RoleMapping> obsolete = current.stream().filter(r -> !r.name().equals(role)).toList();
        if (!obsolete.isEmpty()) {
            api().method(HttpMethod.DELETE).uri("/users/{id}/role-mappings/realm", id).body(obsolete).retrieve().toBodilessEntity();
        }
    }

    void logout(UUID id) {
        api().post().uri("/users/{id}/logout", id).retrieve().toBodilessEntity();
    }

    private RestClient api() {
        if (!configured) throw ApiException.serviceUnavailable("directory-unavailable", "Account management is not configured.");
        return client;
    }

    static ApiException failure(RestClientException error) {
        if (error instanceof RestClientResponseException response) {
            return switch (response.getStatusCode().value()) {
                case 400 -> ApiException.badRequest("The identity provider rejected the account details.");
                case 404 -> ApiException.notFound("Account or role not found.");
                case 409 -> ApiException.conflict("An account with these details already exists.");
                default -> ApiException.badGateway("directory-error", "The identity provider could not complete the request.");
            };
        }
        return ApiException.serviceUnavailable("directory-unavailable", "The identity provider is unavailable.");
    }
}
