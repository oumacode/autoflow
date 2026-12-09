package com.workflow_automation.api_gateway.filter;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import javax.crypto.SecretKey;
import java.util.Set;

@Component
public class JwtAuthFilter implements GlobalFilter, Ordered {

    private static final Set<String> PUBLIC_AUTH_PATHS = Set.of(
            "/api/auth/register",
            "/api/auth/login",
            "/api/auth/verify-email",
            "/api/auth/verify",
            "/api/auth/resend-verification",
            "/api/auth/accept-invitation",
            "/api/auth/invitations/accept",
            "/api/auth/forgot-password",
            "/api/auth/reset-password"
    );

    @Value("${jwt.secret}")
    private String secret;

    private SecretKey getSigningKey() {
        return Keys.hmacShaKeyFor(secret.getBytes());
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        ServerHttpRequest request = exchange.getRequest();
        String path = request.getURI().getPath();

        if (org.springframework.http.HttpMethod.OPTIONS.equals(request.getMethod())) {
            return chain.filter(exchange);
        }

        // Never expose internal service-to-service routes through the public gateway
        if (path.contains("/internal/") || path.endsWith("/internal")) {
            return this.onError(exchange, "Forbidden internal endpoint", org.springframework.http.HttpStatus.FORBIDDEN);
        }

        // Strip any client-supplied trust headers so callers cannot spoof identity or internal auth
        ServerHttpRequest sanitizedRequest = request.mutate()
                .headers(headers -> {
                    headers.remove("X-User-Id");
                    headers.remove("X-Role");
                    headers.remove("X-Organization-Id");
                    headers.remove("X-Internal-Secret");
                })
                .build();

        if (PUBLIC_AUTH_PATHS.contains(path)
                || path.equals("/actuator/health")
                || path.startsWith("/actuator/health/")
                || path.matches("^/api/integrations/.+/callback$")) {
            return chain.filter(exchange.mutate().request(sanitizedRequest).build());
        }

        String authHeader = sanitizedRequest.getHeaders().getFirst("Authorization");

        if (authHeader == null || !authHeader.startsWith("Bearer ")) {
            return this.onError(exchange, "Authorization header is missing or invalid", org.springframework.http.HttpStatus.UNAUTHORIZED);
        }

        String token = authHeader.substring(7);

        try {
            Claims claims = Jwts.parser()
                    .verifyWith(getSigningKey())
                    .build()
                    .parseSignedClaims(token)
                    .getPayload();

            String userId = String.valueOf(claims.get("userId"));
            String role = claims.get("role", String.class);
            String organizationId = String.valueOf(claims.get("organizationId"));

            ServerHttpRequest mutatedRequest = sanitizedRequest.mutate()
                    .header("X-User-Id", userId)
                    .header("X-Role", role != null ? role : "USER")
                    .header("X-Organization-Id", organizationId)
                    .build();

            return chain.filter(exchange.mutate().request(mutatedRequest).build());
        } catch (Exception e) {
            return this.onError(exchange, "Invalid JWT token", org.springframework.http.HttpStatus.UNAUTHORIZED);
        }
    }

    private Mono<Void> onError(ServerWebExchange exchange, String err, org.springframework.http.HttpStatus httpStatus) {
        org.springframework.http.server.reactive.ServerHttpResponse response = exchange.getResponse();
        response.setStatusCode(httpStatus);
        return response.setComplete();
    }

    @Override
    public int getOrder() {
        return -1;
    }
}
