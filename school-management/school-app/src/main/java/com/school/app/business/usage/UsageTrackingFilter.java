package com.school.app.business.usage;

import com.school.auth.security.JwtUtil;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * Counts each authenticated /api request that carries a school (SUPER_ADMIN and the owner carry none). It sits in
 * the security chain after the token check and only adds to a counter in memory. Not a bean: it is created by
 * PerimeterSecurityConfig so Boot does not also register it as a plain servlet filter.
 */
public class UsageTrackingFilter extends OncePerRequestFilter {

    private final UsageRecorder recorder;
    private final JwtUtil jwtUtil;

    public UsageTrackingFilter(UsageRecorder recorder, JwtUtil jwtUtil) {
        this.recorder = recorder;
        this.jwtUtil = jwtUtil;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        try {
            count(request);
        } catch (RuntimeException e) {
            logger.debug("Usage not counted: " + e.getMessage());
        }
        chain.doFilter(request, response);
    }

    private void count(HttpServletRequest request) {
        if (!request.getRequestURI().startsWith("/api/")) return;
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated()) return;
        String header = request.getHeader("Authorization");
        if (header == null || !header.startsWith("Bearer ")) return;
        String token = header.substring(7);
        Long schoolId = jwtUtil.getSchoolIdFromToken(token);
        Long userId = jwtUtil.getUserIdFromToken(token);
        if (schoolId != null && userId != null) recorder.request(schoolId, userId);
    }
}
