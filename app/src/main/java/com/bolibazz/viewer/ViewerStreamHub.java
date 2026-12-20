package com.bolibazz.viewer;

import com.bolibazz.shared.ApiException;
import jakarta.annotation.PreDestroy;
import java.io.IOException;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/**
 * In-memory SSE hub per tournament (C-55, 02-technical-architecture §6): replays missed events or sends
 * {@code SNAPSHOT_REQUIRED}, pushes committed updates, and sends a 25 s heartbeat comment.
 */
@Component
public class ViewerStreamHub {

    public record StreamEvent(long seq, String scope, UUID matchId, String eventType, Map<String, Object> payload,
                              Instant at) {
    }

    private static final long EMITTER_TIMEOUT_MS = 30 * 60 * 1000L;
    private static final int MAX_EMITTERS_PER_TOURNAMENT = 500;

    private final ConcurrentHashMap<UUID, CopyOnWriteArrayList<SseEmitter>> emitters = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<UUID, Long> lastPublishedSeq = new ConcurrentHashMap<>();
    private final ScheduledExecutorService heartbeatExecutor;

    public ViewerStreamHub() {
        this.heartbeatExecutor = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "sse-heartbeat");
            t.setDaemon(true);
            return t;
        });
        this.heartbeatExecutor.scheduleAtFixedRate(this::sendHeartbeats, 25, 25, TimeUnit.SECONDS);
    }

    @PreDestroy
    public void shutdown() {
        heartbeatExecutor.shutdownNow();
    }

    public SseEmitter subscribe(UUID tid, long afterSeq, long latestSeq, List<StreamEvent> backlog, boolean snapshotRequired) {
        CopyOnWriteArrayList<SseEmitter> list = emitters.computeIfAbsent(tid, k -> new CopyOnWriteArrayList<>());
        if (list.size() >= MAX_EMITTERS_PER_TOURNAMENT) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "TOO_MANY_VIEWERS",
                    "Too many live viewers connected right now. Try again shortly.");
        }
        SseEmitter emitter = new SseEmitter(EMITTER_TIMEOUT_MS);
        list.add(emitter);

        Runnable remove = () -> list.remove(emitter);
        emitter.onCompletion(remove);
        emitter.onTimeout(remove);
        emitter.onError(e -> remove.run());

        try {
            if (snapshotRequired) {
                emitter.send(SseEmitter.event()
                        .id(Long.toString(latestSeq))
                        .name("SNAPSHOT_REQUIRED")
                        .data(Map.of("latestSeq", latestSeq), MediaType.APPLICATION_JSON));
            } else {
                emitter.send(SseEmitter.event()
                        .id(Long.toString(latestSeq))
                        .name("CONNECTED")
                        .data(Map.of("latestSeq", latestSeq), MediaType.APPLICATION_JSON));
                for (StreamEvent ev : backlog) {
                    sendEvent(emitter, ev);
                }
            }
        } catch (IOException | IllegalStateException e) {
            list.remove(emitter);
        }
        return emitter;
    }

    /** Closes all open viewer streams for a tournament (e.g. when the viewer code is regenerated). */
    public void disconnectAll(UUID tid) {
        CopyOnWriteArrayList<SseEmitter> list = emitters.remove(tid);
        if (list == null) {
            return;
        }
        for (SseEmitter emitter : list) {
            try {
                emitter.complete();
            } catch (IllegalStateException ignored) {
            }
        }
    }

    public void publish(UUID tid, StreamEvent ev) {
        boolean[] shouldSend = {false};
        lastPublishedSeq.compute(tid, (k, prev) -> {
            if (prev != null && ev.seq() <= prev) {
                return prev;
            }
            shouldSend[0] = true;
            return ev.seq();
        });
        if (!shouldSend[0]) {
            return;
        }
        CopyOnWriteArrayList<SseEmitter> list = emitters.get(tid);
        if (list == null || list.isEmpty()) {
            return;
        }
        for (SseEmitter emitter : list) {
            try {
                sendEvent(emitter, ev);
            } catch (IOException | IllegalStateException e) {
                list.remove(emitter);
            }
        }
    }

    private static void sendEvent(SseEmitter emitter, StreamEvent ev) throws IOException {
        emitter.send(SseEmitter.event()
                .id(Long.toString(ev.seq()))
                .name("TOURNAMENT_EVENT")
                .data(ev, MediaType.APPLICATION_JSON));
    }

    private void sendHeartbeats() {
        for (CopyOnWriteArrayList<SseEmitter> list : emitters.values()) {
            for (SseEmitter emitter : list) {
                try {
                    emitter.send(SseEmitter.event().comment("ping"));
                } catch (IOException | IllegalStateException e) {
                    list.remove(emitter);
                }
            }
        }
    }
}
