package com.bolibazz.auction;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** The purse ledger (LLD §B.2, P-48): points left for a team = SUM(points). Nothing stores a running balance. */
@Repository
public class PurseEntryRepository {

    public record EntryRow(UUID id, UUID tournamentId, UUID teamId, String kind, int points, UUID squadMemberId,
                           UUID topupId, Instant at) {
    }

    private static final String COLS = "id, tournament_id, team_id, kind, points, squad_member_id, topup_id, at";

    private final JdbcClient jdbc;

    public PurseEntryRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public void insert(UUID id, UUID tid, UUID teamId, String kind, int points, UUID squadMemberId, UUID topupId) {
        jdbc.sql("""
                INSERT INTO purse_entry (id, tournament_id, team_id, kind, points, squad_member_id, topup_id)
                VALUES (:id, :tid, :team, :kind, :points, :member, :topup)""")
                .param("id", id).param("tid", tid).param("team", teamId).param("kind", kind).param("points", points)
                .param("member", squadMemberId).param("topup", topupId).update();
    }

    public List<EntryRow> listByTeam(UUID tid, UUID teamId) {
        return jdbc.sql("SELECT " + COLS + " FROM purse_entry WHERE tournament_id = :tid AND team_id = :team ORDER BY at")
                .param("tid", tid).param("team", teamId).query(PurseEntryRepository::map).list();
    }

    public List<EntryRow> listByTournament(UUID tid) {
        return jdbc.sql("SELECT " + COLS + " FROM purse_entry WHERE tournament_id = :tid ORDER BY at")
                .param("tid", tid).query(PurseEntryRepository::map).list();
    }

    /** Points left per team = SUM(points), for every team that has at least a START entry. */
    public Map<UUID, Integer> pointsLeftByTeam(UUID tid) {
        return jdbc.sql("SELECT team_id, SUM(points) AS total FROM purse_entry WHERE tournament_id = :tid GROUP BY team_id")
                .param("tid", tid).query((rs, n) -> Map.entry((UUID) rs.getObject("team_id"), rs.getInt("total"))).list()
                .stream().collect(java.util.stream.Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue));
    }

    static EntryRow map(ResultSet rs, int n) throws SQLException {
        return new EntryRow((UUID) rs.getObject("id"), (UUID) rs.getObject("tournament_id"), (UUID) rs.getObject("team_id"),
                rs.getString("kind"), rs.getInt("points"), (UUID) rs.getObject("squad_member_id"),
                (UUID) rs.getObject("topup_id"), rs.getTimestamp("at").toInstant());
    }
}
