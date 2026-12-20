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
