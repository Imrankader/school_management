package com.school.app.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Collections;

/**
 * Rejects (400) any request that carries MORE THAN ONE Authorization header.
 *
 * Why: the JWT filter validates the first header, but the controllers receive all values joined with a comma, which
 * no longer parses as a token. Controllers that treat "token present but not valid" as "skip the ownership check"
 * (for example the parent check on marks/student/{id}) were then bypassed by a request such as
 * {@code Authorization: Bearer <valid>} plus a second {@code Authorization} header. No legitimate client sends two.
 */
public class SingleAuthorizationHeaderFilter extends OncePerRequestFilter {

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        if (Collections.list(request.getHeaders(HttpHeaders.AUTHORIZATION)).size() > 1) {
            response.setStatus(HttpServletResponse.SC_BAD_REQUEST);
            return;
        }
        chain.doFilter(request, response);
    }
}
