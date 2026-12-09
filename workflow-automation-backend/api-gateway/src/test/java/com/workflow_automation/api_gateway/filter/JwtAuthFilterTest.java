package com.workflow_automation.api_gateway.filter;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

class JwtAuthFilterTest {

    private static final String TEST_SECRET = "test-secret-key-with-at-least-32-characters-1234";

    private JwtAuthFilter filter;

    @BeforeEach
    void setUp() {
        filter = new JwtAuthFilter();
        ReflectionTestUtils.setField(filter, "secret", TEST_SECRET);
    }

    @Test
    void blocksInternalEndpointsWithForbidden() {
        MockServerHttpRequest request = MockServerHttpRequest.get("/api/organizations/internal/1/summary").build();
        MockServerWebExchange exchange = MockServerWebExchange.from(request);

        filter.filter(exchange, ex -> Mono.empty()).block();

        assertEquals(HttpStatus.FORBIDDEN, exchange.getResponse().getStatusCode());
    }

    @Test
    void requiresJwtForProtectedAuthMeEndpoint() {
        MockServerHttpRequest request = MockServerHttpRequest.get("/api/auth/me").build();
        MockServerWebExchange exchange = MockServerWebExchange.from(request);

        filter.filter(exchange, ex -> Mono.empty()).block();

        assertEquals(HttpStatus.UNAUTHORIZED, exchange.getResponse().getStatusCode());
    }

    @Test
    void allowsPublicLoginAndStripsSpoofedHeaders() {
        MockServerHttpRequest request = MockServerHttpRequest.post("/api/auth/login")
                .header("X-User-Id", "999")
                .header("X-Role", "ADMIN")
                .header("X-Organization-Id", "888")
                .header("X-Internal-Secret", "spoofed")
                .build();
        MockServerWebExchange exchange = MockServerWebExchange.from(request);
        AtomicReference<ServerWebExchange> forwarded = new AtomicReference<>();

        GatewayFilterChain chain = ex -> {
            forwarded.set(ex);
            return Mono.empty();
        };

        filter.filter(exchange, chain).block();

        assertNotNull(forwarded.get());
        HttpHeaders headers = forwarded.get().getRequest().getHeaders();
        assertNull(headers.getFirst("X-User-Id"));
        assertNull(headers.getFirst("X-Role"));
        assertNull(headers.getFirst("X-Organization-Id"));
        assertNull(headers.getFirst("X-Internal-Secret"));
    }

    @Test
    void populatesTrustedHeadersFromValidJwt() {
        String token = Jwts.builder()
                .claim("userId", 42L)
                .claim("role", "ADMIN")
                .claim("organizationId", 7L)
                .signWith(Keys.hmacShaKeyFor(TEST_SECRET.getBytes(StandardCharsets.UTF_8)))
                .compact();

        MockServerHttpRequest request = MockServerHttpRequest.get("/api/workflows")
                .header("Authorization", "Bearer " + token)
                .header("X-User-Id", "1")
                .header("X-Internal-Secret", "spoofed")
                .build();
        MockServerWebExchange exchange = MockServerWebExchange.from(request);
        AtomicReference<ServerWebExchange> forwarded = new AtomicReference<>();

        filter.filter(exchange, ex -> {
            forwarded.set(ex);
            return Mono.empty();
        }).block();

        assertNotNull(forwarded.get());
        HttpHeaders headers = forwarded.get().getRequest().getHeaders();
        assertEquals("42", headers.getFirst("X-User-Id"));
        assertEquals("ADMIN", headers.getFirst("X-Role"));
        assertEquals("7", headers.getFirst("X-Organization-Id"));
        assertNull(headers.getFirst("X-Internal-Secret"));
    }
}
