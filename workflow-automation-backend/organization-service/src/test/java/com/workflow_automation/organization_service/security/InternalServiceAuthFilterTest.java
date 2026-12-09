package com.workflow_automation.organization_service.security;

import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.jupiter.api.Assertions.assertEquals;

class InternalServiceAuthFilterTest {

    @Test
    void rejectsInternalRequestWithoutValidSecret() throws Exception {
        InternalServiceAuthFilter filter = new InternalServiceAuthFilter();
        ReflectionTestUtils.setField(filter, "internalSecret", "super-secret");

        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/organizations/internal/1/summary");
        MockHttpServletResponse response = new MockHttpServletResponse();
        FilterChain chain = new MockFilterChain();

        filter.doFilter(request, response, chain);

        assertEquals(HttpStatus.FORBIDDEN.value(), response.getStatus());
    }

    @Test
    void allowsInternalRequestWithValidSecret() throws Exception {
        InternalServiceAuthFilter filter = new InternalServiceAuthFilter();
        ReflectionTestUtils.setField(filter, "internalSecret", "super-secret");

        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/organizations/internal/1/summary");
        request.addHeader("X-Internal-Secret", "super-secret");
        MockHttpServletResponse response = new MockHttpServletResponse();
        FilterChain chain = new MockFilterChain();

        filter.doFilter(request, response, chain);

        assertEquals(HttpStatus.OK.value(), response.getStatus());
    }
}
