package com.bolibazz.identity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bolibazz.identity.AuthController.ChangePasswordRequest;
import com.bolibazz.identity.AuthController.CompletePasswordActionRequest;
import com.bolibazz.identity.AuthController.ForgotPasswordRequest;
import com.bolibazz.identity.AuthController.LoginRequest;
import com.bolibazz.scoring.CorrectionService;
import com.bolibazz.scoring.ScoringController;
import com.bolibazz.scoring.ScoringDtos.ReasonRequest;
import com.bolibazz.scoring.ScoringService;
import com.bolibazz.scoring.ScoringViewService;
import com.bolibazz.scoring.SuperOverService;
import com.bolibazz.shared.ApiException;
import com.bolibazz.shared.FailureRateLimiter;
import com.bolibazz.tournament.ScorerRepository;
import com.bolibazz.tournament.ScorerRepository.ScorerRow;
import com.bolibazz.tournament.ScorerService;
import com.bolibazz.tournament.TournamentService;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.csrf.DefaultCsrfToken;
import org.springframework.security.web.csrf.CsrfToken;

class AuthAndScoringControllerUnitTest {

    @Test
    void authController_coversSignInLogoutMeChangePasswordAndRateLimitBranches() {
        AuthService auth = mock(AuthService.class);
        UserRepository users = mock(UserRepository.class);
        SecurityContextRepository contexts = mock(SecurityContextRepository.class);
        FailureRateLimiter signInLimiter = mock(FailureRateLimiter.class);
        FailureRateLimiter resetLimiter = mock(FailureRateLimiter.class);
        ScorerService scorers = mock(ScorerService.class);
        ScorerRepository scorerRows = mock(ScorerRepository.class);

        AuthController ctrl = new AuthController(auth, users, contexts, signInLimiter, resetLimiter, scorers, scorerRows);

        MockHttpServletRequest req = new MockHttpServletRequest();
        MockHttpServletResponse res = new MockHttpServletResponse();
        req.setAttribute(CsrfToken.class.getName(), new DefaultCsrfToken("X-XSRF-TOKEN", "_csrf", "tok"));

        // sign-in rate limit blocked
        when(signInLimiter.isBlocked("127.0.0.1")).thenReturn(true);
        assertThatThrownBy(() -> ctrl.login(new LoginRequest("u", "p"), req, res)).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> ctrl.scorerLogin(new LoginRequest("s", "p"), req, res)).isInstanceOf(ApiException.class);

        when(signInLimiter.isBlocked("127.0.0.1")).thenReturn(false);
        UUID sid = UUID.randomUUID();
        UUID tid = UUID.randomUUID();
        ScorerRow sRow = new ScorerRow(sid, tid, "sc", "h", true, "ACTIVE", 0);
        when(scorers.authenticate("sc", "pw", "127.0.0.1")).thenReturn(new ScorerService.ScorerSignIn(sRow, "Cup"));
        assertThat(ctrl.scorerLogin(new LoginRequest("sc", "pw"), req, res).mustChangePassword()).isTrue();

        // logout with and without session
        ctrl.logout(new MockHttpServletRequest());
        req.getSession(true);
        ctrl.logout(req);

        // me: scorer, unauthenticated, organizer
        req.setAttribute(CsrfToken.class.getName(), new DefaultCsrfToken("X-XSRF-TOKEN", "_csrf", "tok"));
        ScorerUser scUser = new ScorerUser(sid, tid, "sc", 0);
        when(scorerRows.findById(sid)).thenReturn(Optional.of(sRow));
        when(scorers.tournamentName(tid)).thenReturn("Cup");
        assertThat(ctrl.me(scUser, req).tournamentId()).isEqualTo(tid);
        assertThatThrownBy(() -> ctrl.me("anon", req)).isInstanceOf(ApiException.class);

        UUID uid = UUID.randomUUID();
        SessionUser admin = new SessionUser(uid, "admin", true, 0);
        UserAccount adminAcc = new UserAccount(uid, "admin", "Admin", null, "h", true, false, "ACTIVE", 0, Instant.now());
        when(users.findById(uid)).thenReturn(Optional.of(adminAcc));
        assertThat(ctrl.me(admin, req).roles()).containsExactly("PLATFORM_ADMIN");

        // changePassword: scorer, organizer/admin, unauthenticated
        when(scorers.changePassword(sid, "old", "new")).thenReturn(1);
        ctrl.changePassword(scUser, new ChangePasswordRequest("old", "new"), req, res);
        when(auth.changePassword(uid, "old", "new")).thenReturn(1);
        ctrl.changePassword(admin, new ChangePasswordRequest("old", "new"), req, res);
        assertThatThrownBy(() -> ctrl.changePassword("anon", new ChangePasswordRequest("old", "new"), req, res))
                .isInstanceOf(ApiException.class);

        // forgotPassword & password-action with rate limit
        when(resetLimiter.isBlocked("127.0.0.1")).thenReturn(true);
        assertThatThrownBy(() -> ctrl.forgotPassword(null, req)).isInstanceOf(ApiException.class);
        when(resetLimiter.isBlocked("127.0.0.1")).thenReturn(false);
        ctrl.forgotPassword(null, req);
        ctrl.forgotPassword(new ForgotPasswordRequest("u"), req);
        ctrl.inspectPasswordAction("t", req);
        ctrl.completePasswordAction(null, req);
        ctrl.completePasswordAction(new CompletePasswordActionRequest("t", "np"), req);
    }

    @Test
    void scoringController_coversNullRequestBodyNullBranches() {
        TournamentService tournaments = mock(TournamentService.class);
        ScoringService scoring = mock(ScoringService.class);
        ScoringViewService views = mock(ScoringViewService.class);
        CorrectionService corrections = mock(CorrectionService.class);
        SuperOverService superOvers = mock(SuperOverService.class);

        ScoringController ctrl = new ScoringController(tournaments, scoring, superOvers, corrections, views);
        SessionUser user = new SessionUser(UUID.randomUUID(), "org", false, 0);
        UUID tid = UUID.randomUUID();
        UUID mid = UUID.randomUUID();

        ctrl.walkover(user, tid, mid, "0", null);
        ctrl.suspend(user, tid, mid, "0", null);
        ctrl.abandon(user, tid, mid, "0", null);
        ctrl.returnScorecard(user, tid, mid, "0", null);
        ctrl.reopen(user, tid, mid, "0", null);

        ctrl.abandon(user, tid, mid, "0", new ReasonRequest("wet"));
        ctrl.returnScorecard(user, tid, mid, "0", new ReasonRequest("fix"));
        ctrl.reopen(user, tid, mid, "0", new ReasonRequest("err"));
        verify(scoring).abandon(tid, mid, 0, "wet", com.bolibazz.shared.Audit.Actor.ORGANIZER, user.id());
    }
}
