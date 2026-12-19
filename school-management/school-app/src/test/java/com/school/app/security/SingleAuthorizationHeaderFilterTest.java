package com.school.app.security;

import jakarta.servlet.http.HttpServletResponse;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

/** F6: a request with more than one Authorization header must be rejected before any controller sees it. */
class SingleAuthorizationHeaderFilterTest {

    private final SingleAuthorizationHeaderFilter filter = new SingleAuthorizationHeaderFilter();

    private MockFilterChain run(MockHttpServletRequest request, MockHttpServletResponse response) throws Exception {
        MockFilterChain chain = new MockFilterChain();
        filter.doFilter(request, response, chain);
        return chain;
    }

    @Test
    void twoAuthorizationHeadersAreRejectedAndTheChainIsNotCalled() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/academic/marks/student/2");
        request.addHeader("Authorization", "Bearer first");
        request.addHeader("Authorization", "Bearer second");
        MockHttpServletResponse response = new MockHttpServletResponse();
        MockFilterChain chain = run(request, response);
        assertEquals(HttpServletResponse.SC_BAD_REQUEST, response.getStatus());
        assertNull(chain.getRequest(), "the request must not reach the rest of the chain");
    }

    @Test
    void oneAuthorizationHeaderPassesThrough() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/students");
        request.addHeader("Authorization", "Bearer only-one");
        MockHttpServletResponse response = new MockHttpServletResponse();
        MockFilterChain chain = run(request, response);
        assertEquals(HttpServletResponse.SC_OK, response.getStatus());
        assertNotNull(chain.getRequest());
    }

    @Test
    void noAuthorizationHeaderPassesThroughToTheSecurityChain() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/auth/login");
        MockHttpServletResponse response = new MockHttpServletResponse();
        MockFilterChain chain = run(request, response);
        assertEquals(HttpServletResponse.SC_OK, response.getStatus());
        assertNotNull(chain.getRequest());
    }

    @Test
    void otherRepeatedHeadersAreNotTouched() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/students");
        request.addHeader("Accept", "application/json");
        request.addHeader("Accept", "text/plain");
        MockHttpServletResponse response = new MockHttpServletResponse();
        assertNotNull(run(request, response).getRequest());
    }
}
