package com.bolibazz.standings;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Organizer-recorded random draws breaking level standings ties (BR-STD-06, V010). */
@Repository
public class StandingsDrawRepository {

    public record DrawRow(UUID id, UUID tournamentId, String tiedGroupKey, String orderedTeamIdsJson,
                          String resultsFingerprint, String reason, UUID recordedBy, Instant recordedAt) {
    }

    private final JdbcClient jdbc;

    public StandingsDrawRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public List<DrawRow> listByTournament(UUID tid) {
        return jdbc.sql("""
                SELECT id, tournament_id, tied_group_key, ordered_team_ids::text AS ordered_json,
                       results_fingerprint, reason, recorded_by, recorded_at
                FROM standings_draw
                WHERE tournament_id = :tid
                ORDER BY recorded_at ASC""")
                .param("tid", tid).query(StandingsDrawRepository::map).list();
    }

    public void upsert(UUID id, UUID tid, String tiedGroupKey, String orderedTeamIdsJson,
                       String resultsFingerprint, String reason, UUID recordedBy) {
        jdbc.sql("""
                INSERT INTO standings_draw (id, tournament_id, tied_group_key, ordered_team_ids, results_fingerprint, reason, recorded_by)
                VALUES (:id, :tid, :key, CAST(:teams AS jsonb), :fp, :reason, :by)
                ON CONFLICT (tournament_id, tied_group_key) DO UPDATE SET
                    ordered_team_ids = EXCLUDED.ordered_team_ids,
                    results_fingerprint = EXCLUDED.results_fingerprint,
                    reason = EXCLUDED.reason,
                    recorded_by = EXCLUDED.recorded_by,
                    recorded_at = now()""")
                .param("id", id).param("tid", tid).param("key", tiedGroupKey)
                .param("teams", orderedTeamIdsJson).param("fp", resultsFingerprint)
                .param("reason", reason).param("by", recordedBy).update();
    }

    public void deleteAll(UUID tid) {
        jdbc.sql("DELETE FROM standings_draw WHERE tournament_id = :tid").param("tid", tid).update();
    }

    private static DrawRow map(ResultSet rs, int n) throws SQLException {
        return new DrawRow((UUID) rs.getObject("id"), (UUID) rs.getObject("tournament_id"),
                rs.getString("tied_group_key"), rs.getString("ordered_json"),
                rs.getString("results_fingerprint"), rs.getString("reason"),
                (UUID) rs.getObject("recorded_by"), rs.getTimestamp("recorded_at").toInstant());
    }
}
