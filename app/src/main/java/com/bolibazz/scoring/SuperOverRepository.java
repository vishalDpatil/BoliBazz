package com.bolibazz.scoring;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import tools.jackson.databind.json.JsonMapper;

/** `super_over` rounds: nominated batters/bowler per team, chained until a winner (LLD §B.2, BR-SO-03). */
@Repository
public class SuperOverRepository {

    public record SuperOverRow(UUID id, UUID tournamentId, UUID matchId, int roundNumber, List<UUID> teamABatters,
                               List<UUID> teamBBatters, UUID teamABowler, UUID teamBBowler, UUID winnerTeamId) {
    }

    private static final String COLS = """
            id, tournament_id, match_id, round_number, team_a_batters, team_b_batters, team_a_bowler, team_b_bowler,
            winner_team_id""";

    private final JdbcClient jdbc;
    private final JsonMapper json;

    public SuperOverRepository(JdbcClient jdbc, JsonMapper json) {
        this.jdbc = jdbc;
        this.json = json;
    }

    public void insert(UUID id, UUID tid, UUID matchId, int roundNumber, List<UUID> teamABatters,
                       List<UUID> teamBBatters, UUID teamABowler, UUID teamBBowler) {
        jdbc.sql("""
                INSERT INTO super_over (id, tournament_id, match_id, round_number, team_a_batters, team_b_batters,
                                        team_a_bowler, team_b_bowler)
                VALUES (:id, :tid, :match, :round, CAST(:a AS jsonb), CAST(:b AS jsonb), :bowlerA, :bowlerB)""")
                .param("id", id).param("tid", tid).param("match", matchId).param("round", roundNumber)
                .param("a", json.writeValueAsString(teamABatters)).param("b", json.writeValueAsString(teamBBatters))
                .param("bowlerA", teamABowler).param("bowlerB", teamBBowler).update();
    }

    public List<SuperOverRow> byMatch(UUID tid, UUID matchId) {
        return jdbc.sql("SELECT " + COLS + " FROM super_over WHERE tournament_id = :tid AND match_id = :m ORDER BY round_number")
                .param("tid", tid).param("m", matchId).query((rs, n) -> map(rs)).list();
    }

    public Optional<SuperOverRow> latest(UUID tid, UUID matchId) {
        return jdbc.sql("SELECT " + COLS + " FROM super_over WHERE tournament_id = :tid AND match_id = :m "
                        + "ORDER BY round_number DESC LIMIT 1")
                .param("tid", tid).param("m", matchId).query((rs, n) -> map(rs)).optional();
    }

    public void setWinner(UUID tid, UUID id, UUID winnerTeamId) {
        jdbc.sql("UPDATE super_over SET winner_team_id = :w WHERE tournament_id = :tid AND id = :id")
                .param("w", winnerTeamId).param("tid", tid).param("id", id).update();
    }

    private SuperOverRow map(ResultSet rs) throws SQLException {
        return new SuperOverRow((UUID) rs.getObject("id"), (UUID) rs.getObject("tournament_id"),
                (UUID) rs.getObject("match_id"), rs.getInt("round_number"),
                readIds(rs.getString("team_a_batters")), readIds(rs.getString("team_b_batters")),
                (UUID) rs.getObject("team_a_bowler"), (UUID) rs.getObject("team_b_bowler"),
                (UUID) rs.getObject("winner_team_id"));
    }

    private List<UUID> readIds(String jsonText) {
        return jsonText == null ? List.of() : List.of(json.readValue(jsonText, UUID[].class));
    }
}
