package com.bolibazz.identity;

import com.bolibazz.shared.ProblemWriter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import java.io.IOException;
import com.bolibazz.tournament.ScorerRepository;
import java.util.Set;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Re-checks the signed-in account against the database on every API request:
 * a password reset, password change or disable (credential_version bump) ends old sessions at once (AC-ACC-10),
 * and a temporary password blocks everything except changing it (403 PASSWORD_CHANGE_REQUIRED).
 */
public class AccountStateFilter extends OncePerRequestFilter {

    private static final Set<String> ALLOWED_WHILE_PASSWORD_CHANGE = Set.of(
            "/api/v1/auth/me", "/api/v1/auth/change-password", "/api/v1/auth/logout");

    private record AccountState(String status, int credentialVersion, boolean mustChangePassword) {
    }

    private final UserRepository users;
    private final ScorerRepository scorers;
    private final ProblemWriter problems;

    public AccountStateFilter(UserRepository users, ScorerRepository scorers, ProblemWriter problems) {
        this.users = users;
        this.scorers = scorers;
        this.problems = problems;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = request.getRequestURI();
        return !path.startsWith("/api/") || path.startsWith("/api/v1/viewer/") || path.equals("/api/v1/auth/login")
                || path.equals("/api/v1/auth/scorer/login") || path.equals("/api/v1/auth/forgot-password")
                || path.equals("/api/v1/auth/password-action")
                || path.equals("/api/v1/auth/password-action/complete");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        Object principal = auth == null ? null : auth.getPrincipal();
        AccountState state = null;
        if (principal instanceof SessionUser su) {
            state = users.findById(su.id()).map(a -> new AccountState(a.status(), a.credentialVersion(), a.mustChangePassword()))
                    .orElse(null);
            state = state == null || state.credentialVersion() != su.credentialVersion() ? null : state;
        } else if (principal instanceof ScorerUser sc) {
            state = scorers.findById(sc.id()).map(a -> new AccountState(a.status(), a.credentialVersion(), a.mustChangePassword()))
                    .orElse(null);
            state = state == null || state.credentialVersion() != sc.credentialVersion() ? null : state;
        } else {
            chain.doFilter(request, response);
            return;
        }
        if (state == null || !"ACTIVE".equals(state.status())) {
            HttpSession session = request.getSession(false);
            if (session != null) {
                session.invalidate();
            }
            SecurityContextHolder.clearContext();
            problems.write(response, 401, "SESSION_ENDED", "Your session has ended. Please sign in again.");
            return;
        }
        if (state.mustChangePassword() && !ALLOWED_WHILE_PASSWORD_CHANGE.contains(request.getRequestURI())) {
            problems.write(response, 403, "PASSWORD_CHANGE_REQUIRED", "Set a new password to continue.");
            return;
        }
        chain.doFilter(request, response);
    }
}
