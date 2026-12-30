package com.bolibazz.shared;

import com.bolibazz.identity.AccountStateFilter;
import com.bolibazz.identity.UserRepository;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.intercept.AuthorizationFilter;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.csrf.CsrfException;

@Configuration
public class SecurityConfig {

    @Bean
    SecurityContextRepository securityContextRepository() {
        return new HttpSessionSecurityContextRepository();
    }

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http, SecurityContextRepository contexts,
                                            ProblemWriter problems, UserRepository users,
                                            com.bolibazz.tournament.ScorerRepository scorers) throws Exception {
        http
                // Cookie-to-header CSRF: XSRF-TOKEN cookie -> X-XSRF-TOKEN header (LLD §2).
                // Viewer and registration endpoints are public and use no session, so they need no CSRF token.
                .csrf(c -> c.spa().ignoringRequestMatchers("/api/v1/viewer/**", "/api/v1/register/**"))
                .securityContext(s -> s.securityContextRepository(contexts))
                .authorizeHttpRequests(a -> a
                        .requestMatchers("/api/v1/auth/login", "/api/v1/auth/scorer/login", "/api/v1/auth/me",
                                "/api/v1/auth/forgot-password", "/api/v1/auth/password-action/**",
                                "/api/v1/viewer/**", "/api/v1/register/**", "/api/v1/owner-draw/**").permitAll()
                        .requestMatchers("/api/v1/admin/**").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.GET, "/api/v1/tournaments").hasRole("ORGANIZER")
                        .requestMatchers(HttpMethod.GET, "/api/v1/tournaments/**").hasAnyRole("ORGANIZER", "ADMIN")
                        .requestMatchers("/api/v1/tournaments/**", "/api/v1/templates/**").hasRole("ORGANIZER")
                        .requestMatchers("/api/v1/scorer/**").hasRole("SCORER")
                        .requestMatchers("/api/**").authenticated()
                        .anyRequest().permitAll())
                .exceptionHandling(e -> e
                        .authenticationEntryPoint((req, res, ex) ->
                                problems.write(res, 401, "UNAUTHENTICATED", "Please sign in."))
                        .accessDeniedHandler((req, res, ex) -> {
                            if (ex instanceof CsrfException) {
                                problems.write(res, 403, "CSRF_INVALID",
                                        "Your page is out of date. Reload and try again.");
                            } else {
                                problems.write(res, 403, "FORBIDDEN", "You don't have access to this.");
                            }
                        }))
                .formLogin(f -> f.disable())
                .httpBasic(b -> b.disable())
                .logout(l -> l.disable())
                .requestCache(r -> r.disable())
                .headers(h -> h
                        .contentSecurityPolicy(csp -> csp.policyDirectives(
                                "default-src 'self'; script-src 'self'; style-src 'self' 'unsafe-inline'; "
                                        + "img-src 'self' data: blob:; connect-src 'self'; "
                                        + "frame-ancestors 'none'; object-src 'none'; base-uri 'self'"))
                        .referrerPolicy(r -> r.policy(
                                org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter.ReferrerPolicy.NO_REFERRER)))
                .addFilterAfter(new AccountStateFilter(users, scorers, problems), AuthorizationFilter.class);
        return http.build();
    }
}
