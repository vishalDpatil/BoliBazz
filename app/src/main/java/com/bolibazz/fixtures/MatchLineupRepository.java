package com.bolibazz.fixtures;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** `match_lineup` rows: a team's playing side for a fixture (LLD §B.2). */
@Repository
public class MatchLineupRepository {

    public record LineupRow(UUID id, UUID tournamentId, UUID matchId, UUID teamId, UUID squadMemberId, Instant submittedAt) {
    }

    private static final String COLS = "id, tournament_id, match_id, team_id, squad_member_id, submitted_at";

    private final JdbcClient jdbc;

    public MatchLineupRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public void insert(UUID id, UUID tid, UUID matchId, UUID teamId, UUID squadMemberId) {
        jdbc.sql("""
                INSERT INTO match_lineup (id, tournament_id, match_id, team_id, squad_member_id)
                VALUES (:id, :tid, :match, :team, :member)""")
                .param("id", id).param("tid", tid).param("match", matchId).param("team", teamId)
                .param("member", squadMemberId).update();
    }

    public List<LineupRow> byMatch(UUID tid, UUID matchId) {
        return jdbc.sql("SELECT " + COLS + " FROM match_lineup WHERE tournament_id = :tid AND match_id = :match")
                .param("tid", tid).param("match", matchId).query(MatchLineupRepository::map).list();
    }

    public List<LineupRow> byMatchAndTeam(UUID tid, UUID matchId, UUID teamId) {
        return jdbc.sql("SELECT " + COLS + " FROM match_lineup WHERE tournament_id = :tid AND match_id = :match AND team_id = :team")
                .param("tid", tid).param("match", matchId).param("team", teamId).query(MatchLineupRepository::map).list();
    }

    public void deleteForTeam(UUID tid, UUID matchId, UUID teamId) {
        jdbc.sql("DELETE FROM match_lineup WHERE tournament_id = :tid AND match_id = :match AND team_id = :team")
                .param("tid", tid).param("match", matchId).param("team", teamId).update();
    }

    public boolean existsForTournament(UUID tid) {
        return jdbc.sql("SELECT EXISTS (SELECT 1 FROM match_lineup WHERE tournament_id = :tid)")
                .param("tid", tid).query(Boolean.class).single();
    }

    static LineupRow map(ResultSet rs, int n) throws SQLException {
        return new LineupRow((UUID) rs.getObject("id"), (UUID) rs.getObject("tournament_id"),
                (UUID) rs.getObject("match_id"), (UUID) rs.getObject("team_id"), (UUID) rs.getObject("squad_member_id"),
                rs.getTimestamp("submitted_at").toInstant());
    }
}
