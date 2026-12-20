package com.bolibazz.auction;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** The per-team top-up cash record (LLD §B.2, C-68), organizer-only (BR-TOP-04). */
@Repository
public class TopupActivationRepository {

    public record TopupRow(UUID id, UUID tournamentId, UUID teamId, int seq, int round, int points, int feeInr,
                           UUID activatedBy, Instant activatedAt) {
    }

    private static final String COLS = "id, tournament_id, team_id, seq, round, points, fee_inr, activated_by, activated_at";

    private final JdbcClient jdbc;

    public TopupActivationRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public void insert(UUID id, UUID tid, UUID teamId, int seq, int round, int points, int feeInr, UUID activatedBy) {
        jdbc.sql("""
                INSERT INTO topup_activation (id, tournament_id, team_id, seq, round, points, fee_inr, activated_by)
                VALUES (:id, :tid, :team, :seq, :round, :points, :fee, :by)""")
                .param("id", id).param("tid", tid).param("team", teamId).param("seq", seq).param("round", round)
                .param("points", points).param("fee", feeInr).param("by", activatedBy).update();
    }

    public List<TopupRow> list(UUID tid) {
        return jdbc.sql("SELECT " + COLS + " FROM topup_activation WHERE tournament_id = :tid ORDER BY seq")
                .param("tid", tid).query(TopupActivationRepository::map).list();
    }

    static TopupRow map(ResultSet rs, int n) throws SQLException {
        return new TopupRow((UUID) rs.getObject("id"), (UUID) rs.getObject("tournament_id"), (UUID) rs.getObject("team_id"),
                rs.getInt("seq"), rs.getInt("round"), rs.getInt("points"), rs.getInt("fee_inr"),
                (UUID) rs.getObject("activated_by"), rs.getTimestamp("activated_at").toInstant());
    }
}
