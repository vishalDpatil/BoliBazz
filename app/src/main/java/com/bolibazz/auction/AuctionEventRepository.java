package com.bolibazz.auction;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Append-only auction history (LLD §B.2, BR-AUC-09). seq is allocated under the auction row's lock (P-43). */
@Repository
public class AuctionEventRepository {

    public record EventRow(UUID id, UUID tournamentId, long seq, String type, Integer round, UUID lotId,
                           UUID applicantId, UUID teamId, Integer amount, String reasonCode, String message,
                           boolean isPublic, String actorType, UUID actorId, UUID idempotencyKey, Instant at) {
    }

    private static final String COLS = """
            id, tournament_id, seq, type, round, lot_id, applicant_id, team_id, amount, reason_code, message,
            public, actor_type, actor_id, idempotency_key, at""";

    private final JdbcClient jdbc;

    public AuctionEventRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public long nextSeq(UUID tid) {
        return jdbc.sql("SELECT COALESCE(max(seq), 0) + 1 FROM auction_event WHERE tournament_id = :tid")
                .param("tid", tid).query(Long.class).single();
    }

    public void insert(UUID id, UUID tid, long seq, String type, Integer round, UUID lotId, UUID applicantId,
                       UUID teamId, Integer amount, String reasonCode, String message, boolean isPublic,
                       String actorType, UUID actorId, UUID idempotencyKey) {
        jdbc.sql("""
                INSERT INTO auction_event (id, tournament_id, seq, type, round, lot_id, applicant_id, team_id,
                                           amount, reason_code, message, public, actor_type, actor_id, idempotency_key)
                VALUES (:id, :tid, :seq, :type, :round, :lot, :applicant, :team, :amount, :reasonCode, :message,
                        :pub, :actorType, :actorId, :key)""")
                .param("id", id).param("tid", tid).param("seq", seq).param("type", type).param("round", round)
                .param("lot", lotId).param("applicant", applicantId).param("team", teamId).param("amount", amount)
                .param("reasonCode", reasonCode).param("message", message).param("pub", isPublic)
                .param("actorType", actorType).param("actorId", actorId).param("key", idempotencyKey).update();
    }

    public boolean existsByIdempotencyKey(UUID tid, UUID key) {
        return jdbc.sql("SELECT EXISTS (SELECT 1 FROM auction_event WHERE tournament_id = :tid AND idempotency_key = :key)")
                .param("tid", tid).param("key", key).query(Boolean.class).single();
    }

    /** Organizer history: every event, including blocks (BR-AUC-09). */
    public List<EventRow> listAfter(UUID tid, long afterSeq, int limit) {
        return jdbc.sql("SELECT " + COLS + " FROM auction_event WHERE tournament_id = :tid AND seq > :after"
                + " ORDER BY seq LIMIT :limit")
                .param("tid", tid).param("after", afterSeq).param("limit", limit).query(AuctionEventRepository::map).list();
    }

    /** Public history: public events only (P-46: no blocked bids). */
    public List<EventRow> listPublicAfter(UUID tid, long afterSeq, int limit) {
        return jdbc.sql("SELECT " + COLS + " FROM auction_event WHERE tournament_id = :tid AND seq > :after AND public"
                + " ORDER BY seq LIMIT :limit")
                .param("tid", tid).param("after", afterSeq).param("limit", limit).query(AuctionEventRepository::map).list();
    }

    public long maxSeq(UUID tid) {
        return jdbc.sql("SELECT COALESCE(max(seq), 0) FROM auction_event WHERE tournament_id = :tid")
                .param("tid", tid).query(Long.class).single();
    }

    static EventRow map(ResultSet rs, int n) throws SQLException {
        Object amount = rs.getObject("amount");
        Object round = rs.getObject("round");
        return new EventRow((UUID) rs.getObject("id"), (UUID) rs.getObject("tournament_id"), rs.getLong("seq"),
                rs.getString("type"), round == null ? null : ((Number) round).intValue(), (UUID) rs.getObject("lot_id"),
                (UUID) rs.getObject("applicant_id"), (UUID) rs.getObject("team_id"),
                amount == null ? null : ((Number) amount).intValue(), rs.getString("reason_code"), rs.getString("message"),
                rs.getBoolean("public"), rs.getString("actor_type"), (UUID) rs.getObject("actor_id"),
                (UUID) rs.getObject("idempotency_key"), rs.getTimestamp("at").toInstant());
    }
}
