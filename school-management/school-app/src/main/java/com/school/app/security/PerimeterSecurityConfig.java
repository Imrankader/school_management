package com.school.app.security;

import com.school.app.business.usage.UsageRecorder;
import com.school.app.business.usage.UsageTrackingFilter;
import com.school.auth.security.JwtAuthFilter;
import com.school.auth.security.JwtUtil;
import jakarta.servlet.DispatcherType;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.authorization.AuthorizationDecision;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.Authentication;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.intercept.RequestAuthorizationContext;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

import java.util.function.Supplier;

/**
 * The security perimeter. This replaces the API gateway's JWT filter AND the auth service's own chain.
 *
 * Why this matters: the business controllers authorise using the Authorization header themselves, and treat a
 * request with NO Authorization header as a trusted in-process "internal" call (the caller may then supply
 * schoolId itself). The only thing that ever kept outside callers away from that branch was the gateway
 * rejecting every /api/** request without a valid token. So this chain is DEFAULT DENY: every request needs a
 * valid token unless it is explicitly listed as public below.
 *
 * Behaviour kept from the old stack:
 *  - missing / bad / expired token  -> 401, empty body (what the gateway returned)
 *  - authenticated but wrong role   -> 403 (what the auth service returned)
 *  - public: POST login, parent-login, register; CORS preflight
 * Deliberately stricter than before: the three public auth paths are POST-only (the gateway let any HTTP method
 * through), and only /actuator/health and /actuator/info are public (the old auth service allowed /actuator/**).
 */
@Configuration
@EnableWebSecurity
public class PerimeterSecurityConfig {

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http, JwtAuthFilter jwtAuthFilter,
                                                   UsageRecorder usageRecorder, JwtUtil jwtUtil) throws Exception {
        http
            .csrf(AbstractHttpConfigurer::disable)
            .cors(Customizer.withDefaults())
            .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .exceptionHandling(ex -> ex.authenticationEntryPoint(new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED)))
            .authorizeHttpRequests(auth -> auth
                    // Container error re-dispatch (/error). Without this, every sendError() status -- 403 from a role
                    // rule, 404, 405 -- is re-checked as an unauthenticated request and rewritten to 401.
                    // A client calling /error directly is a normal REQUEST dispatch and still needs a token.
                    .dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
                    // CORS preflight is answered by the CORS filter before reaching here; this only lets a bare OPTIONS through.
                    .requestMatchers(HttpMethod.OPTIONS, "/**").permitAll()
                    .requestMatchers(HttpMethod.POST, "/api/auth/login", "/api/auth/parent-login", "/api/auth/register").permitAll()
                    // ---- role rules for /api/auth/** : moved verbatim from the auth service's SecurityConfig ----
                    .requestMatchers("/api/auth/parents", "/api/auth/parents/**").hasRole("ADMIN")
                    .requestMatchers("/api/auth/staff", "/api/auth/staff/**").hasRole("ADMIN")
                    // teacher portal Birthdays tab (staff birthdays, name + day/month only)
                    .requestMatchers(HttpMethod.GET, "/api/auth/staff-birthdays").hasAnyRole("ADMIN", "TEACHER")
                    .requestMatchers("/api/auth/users/**").hasRole("ADMIN")
                    .requestMatchers("/api/auth/audit-log", "/api/auth/audit-log/**").hasRole("ADMIN")
                    .requestMatchers("/api/auth/feature-toggles/all").hasRole("ADMIN")
                    .requestMatchers(HttpMethod.PUT, "/api/auth/feature-toggles").hasRole("ADMIN")
                    // a school's colour theme: every school role reads it (the whole portal is themed), only the Admin changes it
                    .requestMatchers(HttpMethod.GET, "/api/auth/schools/me/theme").authenticated()
                    .requestMatchers(HttpMethod.PUT, "/api/auth/schools/me/theme").hasRole("ADMIN")
                    .requestMatchers("/api/auth/schools/me", "/api/auth/schools/me/modules").hasRole("ADMIN")
                    .requestMatchers("/api/auth/schools", "/api/auth/schools/**").hasRole("SUPER_ADMIN")
                    .requestMatchers("/api/auth/management-accounts/**").hasRole("SUPER_ADMIN")
                    .requestMatchers("/api/auth/owner-accounts", "/api/auth/owner-accounts/**").hasRole("SUPER_ADMIN")
                    .requestMatchers("/api/management/**").hasRole("SCHOOL_MANAGEMENT")
                    // the business owner's own area: prices, costs, profit -- only that role, nobody else
                    .requestMatchers("/api/business", "/api/business/**").hasRole("BUSINESS_OWNER")
                    .requestMatchers("/api/auth/vacancies", "/api/auth/vacancies/**").hasRole("ADMIN")
                    // school-wide "back up, then clear all data": the school Admin only (the controller also checks)
                    .requestMatchers("/api/school/**").hasRole("ADMIN")
                    // ------------------------------------------------------------------------------------------
                    .requestMatchers(HttpMethod.GET, "/actuator/health", "/actuator/health/**", "/actuator/info").permitAll()
                    // SCHOOL_MANAGEMENT is confined to /api/management/** and BUSINESS_OWNER to /api/business/**
                    // (plus the theme GET, above) -- every other role just needs to be authenticated, same as
                    // before these roles existed.
                    .anyRequest().access(PerimeterSecurityConfig::authenticatedAndNotConfined)
            )
            .addFilterBefore(jwtAuthFilter, UsernamePasswordAuthenticationFilter.class)
            // counts each school request for the owner's usage page; runs once the token has been checked
            .addFilterAfter(new UsageTrackingFilter(usageRecorder, jwtUtil), UsernamePasswordAuthenticationFilter.class)
            // one Authorization header only: see SingleAuthorizationHeaderFilter
            .addFilterBefore(new SingleAuthorizationHeaderFilter(), JwtAuthFilter.class);

        return http.build();
    }

    /**
     * The catch-all's authorization rule: authenticated (a real token, not an anonymous principal) and not a
     * SCHOOL_MANAGEMENT or BUSINESS_OWNER account -- those roles only ever reach this far for a path no earlier,
     * more specific matcher above claimed, i.e. every school module's own API. Confining them here (an allow-list
     * via exclusion) rather than deny-listing every module's path prefix means a brand-new module never
     * needs its own carve-out to stay excluded.
     */
    private static AuthorizationDecision authenticatedAndNotConfined(
            Supplier<Authentication> authentication, RequestAuthorizationContext context) {
        Authentication auth = authentication.get();
        boolean authenticated = auth != null && auth.isAuthenticated() && !(auth instanceof AnonymousAuthenticationToken);
        boolean isConfinedAccount = authenticated && auth.getAuthorities().stream()
                .anyMatch(a -> "ROLE_SCHOOL_MANAGEMENT".equals(a.getAuthority())
                        || "ROLE_BUSINESS_OWNER".equals(a.getAuthority()));
        return new AuthorizationDecision(authenticated && !isConfinedAccount);
    }

    /**
     * JwtAuthFilter is a @Component, which Boot would also register as a plain servlet filter. It belongs only in the
     * security chain above, so switch the automatic registration off.
     */
    @Bean
    public FilterRegistrationBean<JwtAuthFilter> jwtAuthFilterRegistration(JwtAuthFilter filter) {
        FilterRegistrationBean<JwtAuthFilter> registration = new FilterRegistrationBean<>(filter);
        registration.setEnabled(false);
        return registration;
    }
}
