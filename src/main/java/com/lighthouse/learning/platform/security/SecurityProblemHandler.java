package com.lighthouse.learning.platform.security;

import com.lighthouse.learning.platform.web.Problems;
import com.lighthouse.learning.platform.web.RouteNames;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.oauth2.server.resource.InvalidBearerTokenException;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.stereotype.Component;

@Component
public class SecurityProblemHandler implements AuthenticationEntryPoint, AccessDeniedHandler {

    private static final Logger LOG = LoggerFactory.getLogger(SecurityProblemHandler.class);

    @Override
    public void commence(HttpServletRequest request, HttpServletResponse response, AuthenticationException exception)
            throws IOException {
        String reason = exception instanceof InvalidBearerTokenException ? "invalid_token" : "missing_token";
        log("security.authentication", reason, request);
        response.setHeader(HttpHeaders.WWW_AUTHENTICATE, "Bearer");
        write(response, HttpStatus.UNAUTHORIZED, "unauthorized", "Authentication is required.", request);
    }

    @Override
    public void handle(HttpServletRequest request, HttpServletResponse response, AccessDeniedException exception)
            throws IOException {
        log("security.authorization", "insufficient_role", request);
        write(response, HttpStatus.FORBIDDEN, "forbidden", "This operation is not available for the current role.", request);
    }

    private static void log(String operation, String reason, HttpServletRequest request) {
        LOG.atWarn()
                .addKeyValue("operation", operation)
                .addKeyValue("outcome", "denied")
                .addKeyValue("reason", reason)
                .addKeyValue("method", request.getMethod())
                .addKeyValue("route", RouteNames.of(request))
                .log("security.denied");
    }

    private static void write(HttpServletResponse response, HttpStatus status, String type, String detail,
            HttpServletRequest request) throws IOException {
        response.setStatus(status.value());
        response.setContentType(Problems.MEDIA_TYPE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.getWriter().write(Problems.json(status, type, detail, request.getRequestURI()));
    }
}
