package com.workflow_automation.organization_service.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

/**
 * Protects internal service-to-service endpoints with a shared secret header when configured.
 */
@Component
public class InternalServiceAuthFilter extends OncePerRequestFilter {

    private static final String INTERNAL_SECRET_HEADER = "X-Internal-Secret";

    @Value("${internal.service.secret:${INTERNAL_SERVICE_SECRET:}}")
    private String internalSecret;

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = request.getRequestURI();
        return path == null || !path.startsWith("/api/organizations/internal");
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {
        if (internalSecret != null && !internalSecret.isBlank()) {
            String provided = request.getHeader(INTERNAL_SECRET_HEADER);
            if (provided == null || !MessageDigest.isEqual(
                    internalSecret.getBytes(StandardCharsets.UTF_8),
                    provided.getBytes(StandardCharsets.UTF_8)
            )) {
                response.sendError(HttpStatus.FORBIDDEN.value(), "Forbidden internal endpoint");
                return;
            }
        }
        filterChain.doFilter(request, response);
    }
}
