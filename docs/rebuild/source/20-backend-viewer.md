# Backend source: package com.bolibazz.viewer

Part of the BoliBazz full-source export. Each file below is exact. Recreate with `python docs/rebuild/restore_from_docs.py <folder>` or copy by hand.

| File | Lines |
|---|---|
| `app/src/main/java/com/bolibazz/viewer/PostgresStreamBroadcaster.java` | 129 |
| `app/src/main/java/com/bolibazz/viewer/TournamentEventRepository.java` | 61 |
| `app/src/main/java/com/bolibazz/viewer/TournamentEventService.java` | 80 |
| `app/src/main/java/com/bolibazz/viewer/ViewerCodeGuard.java` | 47 |
| `app/src/main/java/com/bolibazz/viewer/ViewerController.java` | 61 |
| `app/src/main/java/com/bolibazz/viewer/ViewerService.java` | 95 |
| `app/src/main/java/com/bolibazz/viewer/ViewerStreamController.java` | 51 |
| `app/src/main/java/com/bolibazz/viewer/ViewerStreamHub.java` | 144 |

<!-- FILE: app/src/main/java/com/bolibazz/viewer/PostgresStreamBroadcaster.java -->
### `app/src/main/java/com/bolibazz/viewer/PostgresStreamBroadcaster.java`
```java
package com.bolibazz.viewer;

import com.bolibazz.viewer.ViewerStreamHub.StreamEvent;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import javax.sql.DataSource;
import org.postgresql.PGConnection;
import org.postgresql.PGNotification;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/**
 * Multi-instance SSE relay backed by PostgreSQL {@code LISTEN / NOTIFY}.
 * Publishes committed tournament events to all app instances and feeds local {@link ViewerStreamHub} emitters.
 */
@Component
public class PostgresStreamBroadcaster {

    static final String CHANNEL = "bolibazz_stream";
    private static final int MAX_NOTIFY_BYTES = 7500;
    private static final Logger log = LoggerFactory.getLogger(PostgresStreamBroadcaster.class);

    public record Envelope(UUID tid, StreamEvent event) {
    }

    private final DataSource dataSource;
    private final JdbcClient jdbc;
    private final ViewerStreamHub hub;
    private final JsonMapper json;
    private final AtomicBoolean running = new AtomicBoolean(true);
    private Thread listenerThread;

    public PostgresStreamBroadcaster(DataSource dataSource, JdbcClient jdbc, ViewerStreamHub hub, JsonMapper json) {
        this.dataSource = dataSource;
        this.jdbc = jdbc;
        this.hub = hub;
        this.json = json;
    }

    @PostConstruct
    void start() {
        listenerThread = new Thread(this::listenLoop, "pg-stream-listener");
        listenerThread.setDaemon(true);
        listenerThread.start();
    }

    @PreDestroy
    void stop() {
        running.set(false);
        if (listenerThread != null) {
            listenerThread.interrupt();
        }
    }

    /** Delivers immediately to local emitters and notifies peer instances via PostgreSQL. */
    public void broadcast(UUID tid, StreamEvent event) {
        hub.publish(tid, event);
        try {
            String payload = json.writeValueAsString(new Envelope(tid, event));
            if (payload.length() <= MAX_NOTIFY_BYTES) {
                jdbc.sql("SELECT pg_notify(:channel, :payload)")
                        .param("channel", CHANNEL)
                        .param("payload", payload)
                        .query(String.class)
                        .optional();
            }
        } catch (Exception e) {
            log.debug("pg_notify failed for tournament {}: {}", tid, e.getMessage());
        }
    }

    private void listenLoop() {
        while (running.get()) {
            try (Connection conn = dataSource.getConnection();
                 Statement stmt = conn.createStatement()) {
                stmt.execute("LISTEN " + CHANNEL);
                PGConnection pgConn = conn.unwrap(PGConnection.class);
                while (running.get() && !conn.isClosed()) {
                    PGNotification[] notifications = pgConn.getNotifications(500);
                    if (notifications != null) {
                        for (PGNotification n : notifications) {
                            handleNotification(n.getParameter());
                        }
                    }
                }
            } catch (SQLException e) {
                if (running.get()) {
                    log.debug("Stream listener reconnecting after SQL error: {}", e.getMessage());
                    sleepQuietly(1000);
                }
            } catch (Exception e) {
                if (running.get()) {
                    log.debug("Stream listener error: {}", e.getMessage());
                    sleepQuietly(1000);
                }
            }
        }
    }

    void handleNotification(String payload) {
        if (payload == null || payload.isBlank()) {
            return;
        }
        try {
            Envelope env = json.readValue(payload, Envelope.class);
            if (env != null && env.tid() != null && env.event() != null) {
                hub.publish(env.tid(), env.event());
            }
        } catch (Exception e) {
            log.debug("Ignoring malformed stream notification: {}", e.getMessage());
        }
    }

    private static void sleepQuietly(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException ie) {
            Thread.currentThread().interrupt();
        }
    }
}
```

<!-- FILE: app/src/main/java/com/bolibazz/viewer/TournamentEventRepository.java -->
### `app/src/main/java/com/bolibazz/viewer/TournamentEventRepository.java`
```java
package com.bolibazz.viewer;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Per-tournament ordered event log for SSE replay (C-55, V010). */
@Repository
public class TournamentEventRepository {

    public record EventRow(UUID id, UUID tournamentId, long seq, String scope, UUID matchId,
                           String eventType, String payloadJson, Instant createdAt) {
    }

    private final JdbcClient jdbc;

    public TournamentEventRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public long nextSeq(UUID tid) {
        return jdbc.sql("UPDATE tournament SET event_seq = event_seq + 1 WHERE id = :tid RETURNING event_seq")
                .param("tid", tid).query(Long.class).single();
    }

    public void insert(UUID id, UUID tid, long seq, String scope, UUID matchId, String eventType, String payloadJson) {
        jdbc.sql("""
                INSERT INTO tournament_event (id, tournament_id, seq, scope, match_id, event_type, payload)
                VALUES (:id, :tid, :seq, :scope, :matchId, :type, CAST(:payload AS jsonb))""")
                .param("id", id).param("tid", tid).param("seq", seq).param("scope", scope)
                .param("matchId", matchId).param("type", eventType).param("payload", payloadJson)
                .update();
    }

    public List<EventRow> listAfter(UUID tid, long afterSeq, int limit) {
        return jdbc.sql("""
                SELECT id, tournament_id, seq, scope, match_id, event_type, payload::text AS payload_text, created_at
                FROM tournament_event
                WHERE tournament_id = :tid AND seq > :afterSeq
                ORDER BY seq ASC
                LIMIT :lim""")
                .param("tid", tid).param("afterSeq", afterSeq).param("lim", limit)
                .query(TournamentEventRepository::map).list();
    }

    public long latestSeq(UUID tid) {
        Long seq = jdbc.sql("SELECT event_seq FROM tournament WHERE id = :tid")
                .param("tid", tid).query(Long.class).optional().orElse(0L);
        return seq == null ? 0L : seq;
    }

    private static EventRow map(ResultSet rs, int n) throws SQLException {
        return new EventRow((UUID) rs.getObject("id"), (UUID) rs.getObject("tournament_id"), rs.getLong("seq"),
                rs.getString("scope"), (UUID) rs.getObject("match_id"), rs.getString("event_type"),
                rs.getString("payload_text"), rs.getTimestamp("created_at").toInstant());
    }
}
```

<!-- FILE: app/src/main/java/com/bolibazz/viewer/TournamentEventService.java -->
### `app/src/main/java/com/bolibazz/viewer/TournamentEventService.java`
```java
package com.bolibazz.viewer;

import com.bolibazz.viewer.TournamentEventRepository.EventRow;
import com.bolibazz.viewer.ViewerStreamHub.StreamEvent;
import com.bolibazz.shared.Ids;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
import tools.jackson.databind.json.JsonMapper;

/**
 * Records per-tournament live events in DB and notifies {@link ViewerStreamHub} only after commit (C-55).
 * Payloads never carry private data (AGENTS rule 3).
 */
@Service
public class TournamentEventService {

    private static final int MAX_REPLAY = 500;

    private final TournamentEventRepository repo;
    private final ViewerStreamHub hub;
    private final PostgresStreamBroadcaster broadcaster;
    private final JsonMapper json;

    public TournamentEventService(TournamentEventRepository repo, ViewerStreamHub hub,
                                  PostgresStreamBroadcaster broadcaster, JsonMapper json) {
        this.repo = repo;
        this.hub = hub;
        this.broadcaster = broadcaster;
        this.json = json;
    }

    @Transactional
    public void publish(UUID tid, String scope, UUID matchId, String eventType, Map<String, Object> payload) {
        Map<String, Object> safePayload = payload == null ? Map.of() : payload;
        long seq = repo.nextSeq(tid);
        String serialized = json.writeValueAsString(safePayload);
        repo.insert(Ids.newId(), tid, seq, scope, matchId, eventType, serialized);
        StreamEvent event = new StreamEvent(seq, scope, matchId, eventType, safePayload, Instant.now());

        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    broadcaster.broadcast(tid, event);
                }
            });
        } else {
            broadcaster.broadcast(tid, event);
        }
    }

    @Transactional(readOnly = true)
    public SseEmitter subscribe(UUID tid, Long afterSeq) {
        long latest = repo.latestSeq(tid);
        if (afterSeq == null || afterSeq <= 0 || afterSeq >= latest) {
            return hub.subscribe(tid, latest, latest, List.of(), false);
        }
        if (latest - afterSeq > MAX_REPLAY) {
            return hub.subscribe(tid, afterSeq, latest, List.of(), true);
        }
        List<StreamEvent> backlog = repo.listAfter(tid, afterSeq, MAX_REPLAY).stream()
                .map(this::toStreamEvent)
                .toList();
        return hub.subscribe(tid, afterSeq, latest, backlog, false);
    }

    @SuppressWarnings("unchecked")
    private StreamEvent toStreamEvent(EventRow row) {
        Map<String, Object> payload = row.payloadJson() == null ? Map.of()
                : json.readValue(row.payloadJson(), Map.class);
        return new StreamEvent(row.seq(), row.scope(), row.matchId(), row.eventType(), payload, row.createdAt());
    }
}
```

<!-- FILE: app/src/main/java/com/bolibazz/viewer/ViewerCodeGuard.java -->
### `app/src/main/java/com/bolibazz/viewer/ViewerCodeGuard.java`
```java
package com.bolibazz.viewer;

import com.bolibazz.shared.ApiException;
import com.bolibazz.shared.ClientAddress;
import com.bolibazz.shared.FailureRateLimiter;
import jakarta.servlet.http.HttpServletRequest;
import java.util.UUID;
import java.util.function.Supplier;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

/**
 * Centralizes per-client rate limiting for failed viewer-code lookups.
 * Only wrong codes are limited; valid codes are always served so spectators sharing venue Wi-Fi aren't blocked.
 */
@Component
public class ViewerCodeGuard {

    private final ViewerService viewerService;
    private final FailureRateLimiter limiter;

    public ViewerCodeGuard(ViewerService viewerService, @Qualifier("viewerCodeLimiter") FailureRateLimiter limiter) {
        this.viewerService = viewerService;
        this.limiter = limiter;
    }

    public UUID resolve(String code, HttpServletRequest request) {
        return run(request, () -> viewerService.resolve(code).tournamentId());
    }

    public <T> T run(HttpServletRequest request, Supplier<T> action) {
        String client = ClientAddress.of(request);
        try {
            return action.get();
        } catch (ApiException e) {
            if ("VIEWER_CODE_INVALID".equals(e.code())) {
                if (limiter.isBlocked(client)) {
                    throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "RATE_LIMITED",
                            "Too many wrong codes from this device. Wait a minute and try again.");
                }
                limiter.recordAttempt(client);
            }
            throw e;
        }
    }
}
```

<!-- FILE: app/src/main/java/com/bolibazz/viewer/ViewerController.java -->
### `app/src/main/java/com/bolibazz/viewer/ViewerController.java`
```java
package com.bolibazz.viewer;

import com.bolibazz.registration.ApplicantService;
import com.bolibazz.shared.ImageResponses;
import jakarta.servlet.http.HttpServletRequest;
import java.time.Duration;
import java.util.UUID;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Public viewer endpoints. No session, no account: the viewer code is the only key, so regenerating it
 * cuts off old links at once (AC-ACC-05). Failed lookups are rate-limited per client address.
 */
@RestController
@RequestMapping("/api/v1/viewer")
public class ViewerController {

    public record ResolveRequest(String code) {
    }

    private final ViewerService viewer;
    private final ViewerCodeGuard guard;
    private final ApplicantService applicants;

    public ViewerController(ViewerService viewer, ViewerCodeGuard guard, ApplicantService applicants) {
        this.viewer = viewer;
        this.guard = guard;
        this.applicants = applicants;
    }

    @PostMapping("/resolve")
    public ViewerService.Resolved resolve(@RequestBody ResolveRequest body, HttpServletRequest request) {
        return guard.run(request, () -> viewer.resolve(body == null ? null : body.code()));
    }

    @GetMapping("/{code}")
    public ResponseEntity<ViewerService.PublicSummary> summary(@PathVariable String code, HttpServletRequest request) {
        ViewerService.PublicSummary s = guard.run(request, () -> viewer.summary(code));
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(s);
    }

    @GetMapping("/{code}/teams/{position}/logo")
    public ResponseEntity<byte[]> logo(@PathVariable String code, @PathVariable int position, HttpServletRequest request) {
        return ImageResponses.of(guard.run(request, () -> viewer.logo(code, position)),
                CacheControl.maxAge(Duration.ofDays(1)).cachePublic());
    }

    /** E-45: only an approved player's photo is ever served here (gated inside {@link ApplicantService#approvedPhoto}). */
    @GetMapping("/{code}/applicants/{id}/photo")
    public ResponseEntity<byte[]> applicantPhoto(@PathVariable String code, @PathVariable UUID id, HttpServletRequest request) {
        return ImageResponses.of(guard.run(request, () -> applicants.approvedPhoto(viewer.resolve(code).tournamentId(), id)),
                CacheControl.maxAge(Duration.ofDays(1)).cachePublic());
    }
}
```

<!-- FILE: app/src/main/java/com/bolibazz/viewer/ViewerService.java -->
### `app/src/main/java/com/bolibazz/viewer/ViewerService.java`
```java
package com.bolibazz.viewer;

import com.bolibazz.shared.ApiException;
import com.bolibazz.tournament.Codes;
import com.bolibazz.tournament.ImageRepository;
import com.bolibazz.tournament.RulesRepository;
import com.bolibazz.tournament.SetupExtrasService;
import com.bolibazz.tournament.TeamRepository;
import com.bolibazz.tournament.TournamentRepository;
import com.bolibazz.tournament.TournamentRow;
import com.bolibazz.tournament.rules.Impact;
import com.bolibazz.tournament.rules.ImpactCalculator;
import com.bolibazz.tournament.rules.Rules;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Read-only public access by viewer code (BR-ACC-04/05/07). Responses are built from an explicit allow-list
 * of public fields: no owner, contact details, fees, refunds, registration token or top-up cash amounts.
 */
@Service
public class ViewerService {

    public record Resolved(UUID tournamentId, String tournamentName) {
    }

    public record PublicTeam(int position, String name, String shortCode, String logoUrl) {
    }

    /** Everything a viewer may see in module 1. Virtual points are public; rupee amounts are not. */
    public record PublicSummary(String tournamentName, String status, String stage, String format, String roundRobin,
                                String playoffFormat, int teamCount, int squadSize, int playingSide, int oversPerSide,
                                int purse, int basePrice, int minIncrement, Impact impact, List<PublicTeam> teams,
                                Instant asOf) {
    }

    private final TournamentRepository tournaments;
    private final RulesRepository rules;
    private final TeamRepository teams;
    private final SetupExtrasService extras;

    public ViewerService(TournamentRepository tournaments, RulesRepository rules, TeamRepository teams,
                         SetupExtrasService extras) {
        this.tournaments = tournaments;
        this.rules = rules;
        this.teams = teams;
        this.extras = extras;
    }

    @Transactional(readOnly = true)
    public Resolved resolve(String rawCode) {
        TournamentRow t = byCode(rawCode);
        return new Resolved(t.id(), t.name());
    }

    @Transactional(readOnly = true)
    public PublicSummary summary(String rawCode) {
        TournamentRow t = byCode(rawCode);
        Rules r = rules.find(t.id()).orElseThrow(ViewerService::invalidCode).rules();
        List<PublicTeam> publicTeams = teams.list(t.id()).stream()
                .map(x -> new PublicTeam(x.position(), x.name(), x.shortCode(), x.logoSha() == null ? null
                        : "/api/v1/viewer/" + t.viewerCode() + "/teams/" + x.position() + "/logo?v=" + x.logoSha().substring(0, 12)))
                .toList();
        Impact impact = ImpactCalculator.calculate(r);
        // Top-up limits are organizer-side money terms; hide them from the public impact numbers.
        Impact publicImpact = new Impact(impact.requiredPool(), impact.rolePool(), impact.leagueMatches(),
                impact.leagueRounds(), impact.playoffMatches(), impact.knockoutMatches(), impact.knockoutRounds(),
                impact.totalMatches(), impact.auctionPoints(), impact.minimumSpend(), null, impact.bowlersNeeded());
        return new PublicSummary(t.name(), t.status(), t.stage(), r.format().name(), r.roundRobin().name(),
                r.playoffFormat().name(), r.teamCount(), r.squadSize(), r.playingSide(), r.oversPerSide(), r.purse(),
                r.basePrice(), r.minIncrement(), publicImpact, publicTeams, Instant.now());
    }

    @Transactional(readOnly = true)
    public ImageRepository.Image logo(String rawCode, int position) {
        TournamentRow t = byCode(rawCode);
        TeamRepository.TeamRow team = teams.list(t.id()).stream().filter(x -> x.position() == position).findFirst()
                .orElseThrow(() -> ApiException.notFound("LOGO_NOT_FOUND", "This team has no logo."));
        return extras.logoOf(t.id(), team);
    }

    private TournamentRow byCode(String rawCode) {
        String code = Codes.normalizeViewerCode(rawCode).orElseThrow(ViewerService::invalidCode);
        return tournaments.findByViewerCode(code).orElseThrow(ViewerService::invalidCode);
    }

    /** Same answer for a malformed, unknown or replaced code, so nothing can be learned by guessing. */
    static ApiException invalidCode() {
        return ApiException.notFound("VIEWER_CODE_INVALID",
                "That viewer code doesn't work. Check it with the organizer; it may have been changed.");
    }
}
```

<!-- FILE: app/src/main/java/com/bolibazz/viewer/ViewerStreamController.java -->
### `app/src/main/java/com/bolibazz/viewer/ViewerStreamController.java`
```java
package com.bolibazz.viewer;

import jakarta.servlet.http.HttpServletRequest;
import java.util.UUID;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/**
 * Public SSE live-update endpoint (C-55, 02-technical-architecture §6): replays missed events by
 * {@code Last-Event-ID} or {@code ?afterSeq=} and keeps connections open on virtual threads.
 */
@RestController
@RequestMapping("/api/v1/viewer/{code}")
public class ViewerStreamController {

    private final ViewerCodeGuard guard;
    private final TournamentEventService events;

    public ViewerStreamController(ViewerCodeGuard guard, TournamentEventService events) {
        this.guard = guard;
        this.events = events;
    }

    @GetMapping(path = "/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter stream(
            @PathVariable String code,
            @RequestHeader(value = "Last-Event-ID", required = false) String lastEventId,
            @RequestParam(value = "afterSeq", required = false) Long afterSeq,
            HttpServletRequest request) {
        UUID tid = guard.resolve(code, request);
        Long cursor = afterSeq != null ? afterSeq : parseSeq(lastEventId);
        return events.subscribe(tid, cursor);
    }

    private static Long parseSeq(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            return Long.parseLong(raw.trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
```

<!-- FILE: app/src/main/java/com/bolibazz/viewer/ViewerStreamHub.java -->
### `app/src/main/java/com/bolibazz/viewer/ViewerStreamHub.java`
```java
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
```
