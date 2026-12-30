package com.bolibazz.viewer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bolibazz.shared.ApiException;
import com.bolibazz.viewer.TournamentEventRepository.EventRow;
import com.bolibazz.viewer.ViewerStreamHub.StreamEvent;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import javax.sql.DataSource;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
import tools.jackson.databind.json.JsonMapper;

class ViewerBranchCoverageTest {

    @Test
    void viewerStreamHub_coversSubscribeBacklogSnapshotDisconnectPublishAndHeartbeats() {
        ViewerStreamHub hub = new ViewerStreamHub();
        UUID tid = UUID.randomUUID();
        try {
            StreamEvent e1 = new StreamEvent(1L, "AUCTION", null, "BID", Map.of("a", 1), Instant.now());
            StreamEvent e2 = new StreamEvent(2L, "AUCTION", null, "BID", Map.of("a", 2), Instant.now());

            // snapshotRequired=true
            SseEmitter snap = hub.subscribe(tid, 1L, 600L, List.of(), true);
            assertThat(snap).isNotNull();

            // backlog
            SseEmitter withBacklog = hub.subscribe(tid, 0L, 2L, List.of(e1, e2), false);
            assertThat(withBacklog).isNotNull();

            // publish deduplication (seq <= prev ignored, higher seq sent)
            hub.publish(tid, e2);
            hub.publish(tid, e1); // duplicate/older seq -> ignored
            hub.publish(UUID.randomUUID(), e2); // no emitters for other tid

            // disconnectAll when present and when absent
            hub.disconnectAll(tid);
            hub.disconnectAll(tid);
        } finally {
            hub.shutdown();
        }
    }

    @Test
    void viewerStreamHub_tooManyViewersThrows503() {
        ViewerStreamHub hub = new ViewerStreamHub();
        UUID tid = UUID.randomUUID();
        try {
            for (int i = 0; i < 500; i++) {
                hub.subscribe(tid, 0L, 0L, List.of(), false);
            }
            assertThatThrownBy(() -> hub.subscribe(tid, 0L, 0L, List.of(), false))
                    .isInstanceOf(ApiException.class);
        } finally {
            hub.shutdown();
        }
    }

    @Test
    void postgresStreamBroadcaster_coversBroadcastAndHandleNotificationBranches() {
        DataSource ds = mock(DataSource.class);
        JdbcClient jdbc = mock(JdbcClient.class);
        ViewerStreamHub hub = mock(ViewerStreamHub.class);
        JsonMapper json = JsonMapper.builder().build();

        PostgresStreamBroadcaster broadcaster = new PostgresStreamBroadcaster(ds, jdbc, hub, json);
        UUID tid = UUID.randomUUID();
        StreamEvent ev = new StreamEvent(5L, "MATCH", UUID.randomUUID(), "BALL", Map.of("runs", 1), Instant.now());

        // broadcast catches jdbc exception gracefully
        when(jdbc.sql(any(String.class))).thenThrow(new RuntimeException("no db"));
        broadcaster.broadcast(tid, ev);
        verify(hub).publish(tid, ev);

        // payload > MAX_NOTIFY_BYTES skips pg_notify
        StreamEvent huge = new StreamEvent(6L, "MATCH", null, "BALL", Map.of("big", "x".repeat(8000)), Instant.now());
        broadcaster.broadcast(tid, huge);

        // handleNotification branches
        broadcaster.handleNotification(null);
        broadcaster.handleNotification("   ");
        broadcaster.handleNotification("{bad json");
        broadcaster.handleNotification("{}");
        String validPayload = json.writeValueAsString(new PostgresStreamBroadcaster.Envelope(tid, ev));
        broadcaster.handleNotification(validPayload);
        verify(hub, org.mockito.Mockito.times(2)).publish(tid, ev);

        broadcaster.stop();
    }

    @Test
    void tournamentEventService_coversSubscribeBranchesAndPublish() {
        TournamentEventRepository repo = mock(TournamentEventRepository.class);
        ViewerStreamHub hub = mock(ViewerStreamHub.class);
        PostgresStreamBroadcaster broadcaster = mock(PostgresStreamBroadcaster.class);
        JsonMapper json = JsonMapper.builder().build();
        TournamentEventService svc = new TournamentEventService(repo, hub, broadcaster, json);

        UUID tid = UUID.randomUUID();
        when(repo.nextSeq(tid)).thenReturn(1L);
        svc.publish(tid, "MATCH", null, "TEST", null);
        verify(broadcaster).broadcast(eq(tid), any());

        when(repo.latestSeq(tid)).thenReturn(600L);
        svc.subscribe(tid, null);
        svc.subscribe(tid, 0L);
        svc.subscribe(tid, 600L);
        svc.subscribe(tid, 10L); // > MAX_REPLAY -> snapshotRequired=true

        EventRow r1 = new EventRow(UUID.randomUUID(), tid, 599L, "MATCH", null, "BALL", null, Instant.now());
        EventRow r2 = new EventRow(UUID.randomUUID(), tid, 600L, "MATCH", null, "BALL", "{\"x\":1}", Instant.now());
        when(repo.listAfter(eq(tid), eq(598L), anyInt())).thenReturn(List.of(r1, r2));
        svc.subscribe(tid, 598L);
        verify(hub).subscribe(eq(tid), eq(598L), eq(600L), any(), eq(false));
        verify(hub, never()).disconnectAll(any());
    }
}
