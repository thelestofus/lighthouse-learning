package com.lighthouse.learning.platform.security;

import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;

@Component
public class CurrentUser {

    public AuthenticatedUser require() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (!(authentication instanceof JwtAuthenticationToken token)) {
            throw new AccessDeniedException("No authenticated user");
        }
        LighthouseRole role = token.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .map(LighthouseRole::fromAuthority)
                .flatMap(java.util.Optional::stream)
                .findFirst()
                .orElseThrow(() -> new AccessDeniedException("No single application role"));
        return new AuthenticatedUser(
                token.getToken().getSubject(),
                token.getToken().getClaimAsString("preferred_username"),
                token.getToken().getClaimAsString("email"),
                role);
    }
}
