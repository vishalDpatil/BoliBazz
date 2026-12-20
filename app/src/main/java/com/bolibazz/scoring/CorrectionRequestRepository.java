package com.bolibazz.scoring;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import tools.jackson.databind.json.JsonMapper;

/** `correction_request` rows: proposals against a delivery, as a before/after snapshot (LLD §B.2, P-59). */
@Repository
public class CorrectionRequestRepository {

    public record CorrectionRow(UUID id, UUID tournamentId, UUID matchId, UUID deliveryId, String originalSnapshot,
                                String proposedChange, String reason, String proposedBy, String status,
                                boolean requiresVoidApproval, Boolean voidApproved, UUID decidedBy, Instant decidedAt,
                                Instant createdAt) {
    }

    private static final String COLS = """
            id, tournament_id, match_id, delivery_id, original_snapshot, proposed_change, reason, proposed_by,
            status, requires_void_approval, void_approved, decided_by, decided_at, created_at""";

    private final JdbcClient jdbc;
    private final JsonMapper json;

    public CorrectionRequestRepository(JdbcClient jdbc, JsonMapper json) {
        this.jdbc = jdbc;
        this.json = json;
    }

    public void insert(UUID id, UUID tid, UUID matchId, UUID deliveryId, Object originalSnapshot,
                       Object proposedChange, String reason, String proposedBy) {
        jdbc.sql("""
                INSERT INTO correction_request (id, tournament_id, match_id, delivery_id, original_snapshot,
                                                proposed_change, reason, proposed_by)
                VALUES (:id, :tid, :match, :delivery, CAST(:original AS jsonb), CAST(:proposed AS jsonb), :reason, :by)""")
                .param("id", id).param("tid", tid).param("match", matchId).param("delivery", deliveryId)
                .param("original", json.writeValueAsString(originalSnapshot))
                .param("proposed", json.writeValueAsString(proposedChange))
                .param("reason", reason).param("by", proposedBy).update();
    }

    public Optional<CorrectionRow> find(UUID tid, UUID id) {
        return jdbc.sql("SELECT " + COLS + " FROM correction_request WHERE tournament_id = :tid AND id = :id")
                .param("tid", tid).param("id", id).query(CorrectionRequestRepository::map).optional();
    }

    public Optional<CorrectionRow> findForUpdate(UUID tid, UUID id) {
        return jdbc.sql("SELECT " + COLS + " FROM correction_request WHERE tournament_id = :tid AND id = :id FOR UPDATE")
                .param("tid", tid).param("id", id).query(CorrectionRequestRepository::map).optional();
    }

    public Optional<CorrectionRow> pendingForMatch(UUID tid, UUID matchId) {
        return jdbc.sql("SELECT " + COLS + " FROM correction_request WHERE tournament_id = :tid AND match_id = :m "
                        + "AND status = 'PENDING' ORDER BY created_at DESC LIMIT 1")
                .param("tid", tid).param("m", matchId).query(CorrectionRequestRepository::map).optional();
    }

    public void markRequiresVoidApproval(UUID tid, UUID id, boolean requires) {
        jdbc.sql("UPDATE correction_request SET requires_void_approval = :r WHERE tournament_id = :tid AND id = :id")
                .param("r", requires).param("tid", tid).param("id", id).update();
    }

    public void decide(UUID tid, UUID id, String status, Boolean voidApproved, UUID decidedBy) {
        jdbc.sql("""
                UPDATE correction_request SET status = :status, void_approved = :voidApproved,
                                              decided_by = :decidedBy, decided_at = now()
                WHERE tournament_id = :tid AND id = :id""")
                .param("status", status).param("voidApproved", voidApproved).param("decidedBy", decidedBy)
                .param("tid", tid).param("id", id).update();
    }

    static CorrectionRow map(ResultSet rs, int n) throws SQLException {
        Timestamp decidedAt = rs.getTimestamp("decided_at");
        return new CorrectionRow((UUID) rs.getObject("id"), (UUID) rs.getObject("tournament_id"),
                (UUID) rs.getObject("match_id"), (UUID) rs.getObject("delivery_id"), rs.getString("original_snapshot"),
                rs.getString("proposed_change"), rs.getString("reason"), rs.getString("proposed_by"),
                rs.getString("status"), rs.getBoolean("requires_void_approval"), (Boolean) rs.getObject("void_approved"),
                (UUID) rs.getObject("decided_by"), decidedAt == null ? null : decidedAt.toInstant(),
                rs.getTimestamp("created_at").toInstant());
    }
}
