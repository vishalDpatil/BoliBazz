package com.bolibazz.viewer;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bolibazz.identity.AuthService;
import com.bolibazz.identity.PasswordActionRepository;
import com.bolibazz.identity.PasswordCheck;
import com.bolibazz.identity.UserAccount;
import com.bolibazz.identity.UserRepository;
import com.bolibazz.shared.ApiException;
import com.bolibazz.shared.Audit;
import com.bolibazz.viewer.ViewerStreamHub.StreamEvent;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import javax.sql.DataSource;
import org.junit.jupiter.api.Test;
import org.postgresql.PGConnection;
import org.postgresql.PGNotification;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import tools.jackson.databind.json.JsonMapper;

class AuthAndBroadcasterDeepTest {

    @Test
    void postgresStreamBroadcaster_coversBroadcastHandleNotificationAndListenLoop() throws Exception {
        ViewerStreamHub hub = mock(ViewerStreamHub.class);
        JdbcClient jdbc = mock(JdbcClient.class);
        DataSource ds = mock(DataSource.class);
        JsonMapper json = new JsonMapper();

        PostgresStreamBroadcaster b = new PostgresStreamBroadcaster(ds, jdbc, hub, json);
        UUID tid = UUID.randomUUID();
        StreamEvent ev = new StreamEvent(1L, "SCORE", null, "BALL", Map.of("x", 1), Instant.now());

        // broadcast: oversize payload skips pg_notify; normal payload calls jdbc (exception swallowed)
        StreamEvent big = new StreamEvent(2L, "SCORE", null, "BIG", Map.of("d", "x".repeat(8000)), Instant.now());
        b.broadcast(tid, big);
        verify(hub).publish(tid, big);

        when(jdbc.sql(any())).thenThrow(new RuntimeException("db down"));
        b.broadcast(tid, ev);

        // handleNotification: null, blank, malformed, incomplete envelope, valid
        b.handleNotification(null);
        b.handleNotification("  ");
        b.handleNotification("{bad");
        b.handleNotification("{\"tid\":null,\"event\":null}");
        String valid = json.writeValueAsString(new PostgresStreamBroadcaster.Envelope(tid, ev));
        b.handleNotification(valid);
        verify(hub, org.mockito.Mockito.times(3)).publish(eq(tid), any());

        // start/stop & listenLoop with mock PGConnection
        Connection conn = mock(Connection.class);
        Statement stmt = mock(Statement.class);
        PGConnection pgConn = mock(PGConnection.class);
        PGNotification notif = mock(PGNotification.class);
        when(notif.getParameter()).thenReturn(valid);
        when(ds.getConnection()).thenReturn(conn).thenThrow(new SQLException("stop"));
        when(conn.createStatement()).thenReturn(stmt);
        when(conn.unwrap(PGConnection.class)).thenReturn(pgConn);
        when(conn.isClosed()).thenReturn(false, true);
        when(pgConn.getNotifications(500)).thenReturn(new PGNotification[]{notif});

        b.start();
        Thread.sleep(150);
        b.stop();
        verify(hub, org.mockito.Mockito.atLeast(3)).publish(eq(tid), any());
    }

    @Test
    void authService_coversAuthenticateChangePasswordAndCreateOrganizerGuards() {
        UserRepository users = mock(UserRepository.class);
        PasswordActionRepository actions = mock(PasswordActionRepository.class);
        BCryptPasswordEncoder enc = new BCryptPasswordEncoder(4);
        Audit audit = mock(Audit.class);
        PasswordCheck passwords = mock(PasswordCheck.class);
        Clock clock = Clock.fixed(Instant.parse("2026-01-01T10:00:00Z"), ZoneOffset.UTC);

        AuthService svc = new AuthService(users, actions, enc, audit, passwords, clock);

        UUID uid = UUID.randomUUID();
        String hash = enc.encode("OldPass123!");
        UserAccount disabled = new UserAccount(uid, "org1", "Org", null, hash, false, false, "DISABLED", 0, Instant.now());
        when(users.findByUsername("org1")).thenReturn(Optional.of(disabled));
        assertThatThrownBy(() -> svc.authenticate(" ", "pw", "1.1.1.1")).isInstanceOf(java.util.NoSuchElementException.class);
        assertThatThrownBy(() -> svc.authenticate("org1", "OldPass123!", "1.1.1.1")).isInstanceOf(ApiException.class);

        UserAccount active = new UserAccount(uid, "org1", "Org", null, hash, false, false, "ACTIVE", 0, Instant.now());
        when(users.findByUsername("org1")).thenReturn(Optional.of(active));
        svc.authenticate("org1", "OldPass123!", "1.1.1.1");
        verify(users).recordSignIn(uid);

        when(users.findById(uid)).thenReturn(Optional.of(active));
        assertThatThrownBy(() -> svc.changePassword(uid, null, "NewPass123!")).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> svc.changePassword(uid, "OldPass123!", "OldPass123!")).isInstanceOf(ApiException.class);
        svc.changePassword(uid, "OldPass123!", "NewPass123!");
        verify(users).changePassword(eq(uid), any(), eq(false));

        assertThatThrownBy(() -> svc.createOrganizer(uid, "!", "Name", null)).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> svc.createOrganizer(uid, "validuser", " ", null)).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> svc.createOrganizer(uid, "org1", "Org", null)).isInstanceOf(ApiException.class);
        verify(users, never()).insert(any(), eq("org1"), any(), any(), any(), eq(false));
    }
}
