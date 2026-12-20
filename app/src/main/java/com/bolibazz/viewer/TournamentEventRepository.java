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
