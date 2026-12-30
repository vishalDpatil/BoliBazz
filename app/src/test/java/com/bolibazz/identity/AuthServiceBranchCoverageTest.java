package com.bolibazz.identity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bolibazz.identity.PasswordActionRepository.TokenRow;
import com.bolibazz.shared.ApiException;
import com.bolibazz.shared.Audit;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

class AuthServiceBranchCoverageTest {

    private static final Instant NOW = Instant.parse("2026-12-25T10:00:00Z");

    private static AuthService service(UserRepository users, PasswordActionRepository actions) {
        BCryptPasswordEncoder enc = new BCryptPasswordEncoder(4);
        Clock clock = Clock.fixed(NOW, ZoneId.of("UTC"));
        return new AuthService(users, actions, enc, mock(Audit.class), new PasswordCheck(enc, clock), clock);
    }

    @Test
    void authenticate_andChangePassword_coverDisabledAndValidationBranches() {
        UserRepository users = mock(UserRepository.class);
        PasswordActionRepository actions = mock(PasswordActionRepository.class);
        AuthService svc = service(users, actions);

        BCryptPasswordEncoder enc = new BCryptPasswordEncoder(4);
        String hash = enc.encode("valid-pass-123");
        UUID uid = UUID.randomUUID();
        UserAccount disabled = new UserAccount(uid, "vikas", "Vikas", null, hash, false, false, "DISABLED", 1, null);
        when(users.findByUsername("vikas")).thenReturn(Optional.of(disabled));

        assertThatThrownBy(() -> svc.authenticate("vikas", "valid-pass-123", "1.1.1.1"))
                .isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> svc.authenticate("   ", "x", "1.1.1.1"))
                .isInstanceOf(ApiException.class);

        UserAccount active = new UserAccount(uid, "vikas", "Vikas", null, hash, false, false, "ACTIVE", 1, null);
        when(users.findById(uid)).thenReturn(Optional.of(active));
        assertThatThrownBy(() -> svc.changePassword(uid, null, "new-strong-123")).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> svc.changePassword(uid, "wrong", "new-strong-123")).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> svc.changePassword(uid, "valid-pass-123", "short")).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> svc.changePassword(uid, "valid-pass-123", "valid-pass-123")).isInstanceOf(ApiException.class);
    }

    @Test
    void createOrganizer_resetPassword_andActionTokens_coverAllErrorBranches() {
        UserRepository users = mock(UserRepository.class);
        PasswordActionRepository actions = mock(PasswordActionRepository.class);
        AuthService svc = service(users, actions);
        UUID adminId = UUID.randomUUID();
        UUID orgId = UUID.randomUUID();

        // createOrganizer validation
        assertThatThrownBy(() -> svc.createOrganizer(adminId, "ab", "Name", null)).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> svc.createOrganizer(adminId, null, "Name", null)).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> svc.createOrganizer(adminId, "vikas", "", null)).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> svc.createOrganizer(adminId, "vikas", "x".repeat(61), null)).isInstanceOf(ApiException.class);
        when(users.findByUsername("taken")).thenReturn(Optional.of(
                new UserAccount(orgId, "taken", "Taken", null, "h", false, false, "ACTIVE", 1, null)));
        assertThatThrownBy(() -> svc.createOrganizer(adminId, "taken", "Name", "   ")).isInstanceOf(ApiException.class);

        // resetPassword & setOrganizerStatus
        when(users.findById(orgId)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> svc.resetPassword(adminId, orgId)).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> svc.setOrganizerStatus(adminId, orgId, false)).isInstanceOf(ApiException.class);

        UserAccount adminAcc = new UserAccount(orgId, "admin", "Admin", null, "h", true, false, "ACTIVE", 1, null);
        when(users.findById(orgId)).thenReturn(Optional.of(adminAcc));
        assertThatThrownBy(() -> svc.resetPassword(adminId, orgId)).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> svc.setOrganizerStatus(adminId, orgId, false)).isInstanceOf(ApiException.class);

        UserAccount disabledAcc = new UserAccount(orgId, "org", "Org", null, "h", false, false, "DISABLED", 1, null);
        when(users.findById(orgId)).thenReturn(Optional.of(disabledAcc));
        assertThatThrownBy(() -> svc.resetPassword(adminId, orgId)).isInstanceOf(ApiException.class);

        // requestPasswordReset branches
        svc.requestPasswordReset(null);
        svc.requestPasswordReset("   ");
        when(users.findByUsername("missing")).thenReturn(Optional.empty());
        svc.requestPasswordReset("missing");
        when(users.findByUsername("admin")).thenReturn(Optional.of(adminAcc));
        svc.requestPasswordReset("admin");
        when(users.findByUsername("disabled")).thenReturn(Optional.of(disabledAcc));
        svc.requestPasswordReset("disabled");
        UserAccount activeAcc = new UserAccount(orgId, "active", "Active", null, "h", false, false, "ACTIVE", 1, null);
        when(users.findByUsername("active")).thenReturn(Optional.of(activeAcc));
        when(actions.hasPendingRequest(orgId)).thenReturn(true);
        svc.requestPasswordReset("active");
        verify(actions, never()).insertResetRequestIfNonePending(any(), any(), any());

        // resolveResetRequest / dismissResetRequest not found
        UUID reqId = UUID.randomUUID();
        when(actions.findPendingRequestById(reqId)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> svc.resolveResetRequest(adminId, reqId)).isInstanceOf(ApiException.class);
        when(actions.dismissRequest(reqId, adminId)).thenReturn(0);
        assertThatThrownBy(() -> svc.dismissResetRequest(adminId, reqId)).isInstanceOf(ApiException.class);

        // validateActionToken branches
        assertThatThrownBy(() -> svc.inspectPasswordAction(null)).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> svc.inspectPasswordAction("   ")).isInstanceOf(ApiException.class);
        when(actions.findTokenByHash(any())).thenReturn(Optional.empty());
        assertThatThrownBy(() -> svc.inspectPasswordAction("badtoken")).isInstanceOf(ApiException.class);

        TokenRow used = new TokenRow(UUID.randomUUID(), orgId, "h", "SETUP", NOW.plusSeconds(60), NOW);
        when(actions.findTokenByHash(any())).thenReturn(Optional.of(used));
        assertThatThrownBy(() -> svc.inspectPasswordAction("t")).isInstanceOf(ApiException.class);

        TokenRow expired = new TokenRow(UUID.randomUUID(), orgId, "h", "SETUP", NOW.minusSeconds(10), null);
        when(actions.findTokenByHash(any())).thenReturn(Optional.of(expired));
        assertThatThrownBy(() -> svc.inspectPasswordAction("t")).isInstanceOf(ApiException.class);

        TokenRow valid = new TokenRow(UUID.randomUUID(), orgId, "h", "SETUP", NOW.plusSeconds(60), null);
        when(actions.findTokenByHash(any())).thenReturn(Optional.of(valid));
        when(users.findById(orgId)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> svc.inspectPasswordAction("t")).isInstanceOf(ApiException.class);

        when(users.findById(orgId)).thenReturn(Optional.of(disabledAcc));
        assertThatThrownBy(() -> svc.inspectPasswordAction("t")).isInstanceOf(ApiException.class);

        when(users.findById(orgId)).thenReturn(Optional.of(activeAcc));
        assertThat(svc.inspectPasswordAction("t").username()).isEqualTo("active");
        when(actions.markTokenUsed(valid.id(), NOW)).thenReturn(0);
        assertThatThrownBy(() -> svc.completePasswordAction("t", "new-strong-phrase")).isInstanceOf(ApiException.class);
    }
}
