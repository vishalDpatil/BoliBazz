package com.bolibazz.fixtures;

import java.sql.Date;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Time;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** `match` rows: one per fixture, covering league, knockout and playoff stages alike (LLD §B.2, P-52). */
@Repository
public class MatchRepository {

    public record MatchRow(UUID id, UUID tournamentId, String stage, Integer roundRobinRound, Integer knockoutRound,
                           String slotLabel, UUID homeTeamId, UUID awayTeamId, String homePlaceholder,
                           String awayPlaceholder, boolean bye, LocalDate scheduledDate, LocalTime scheduledTime,
                           String court, String status, UUID winnerTeamId, String walkoverReason,
                           UUID repeatBowlerTeamId, Instant lineupLockedAt, int version,
                           Integer matchOrder, boolean rescheduled, String rescheduleReason) {
    }

    private static final String COLS = """
            id, tournament_id, stage, round_robin_round, knockout_round, slot_label, home_team_id, away_team_id,
            home_placeholder, away_placeholder, bye, scheduled_date, scheduled_time, court, status, winner_team_id,
            walkover_reason, repeat_bowler_team_id, lineup_locked_at, version,
            match_order, rescheduled, reschedule_reason""";

    private final JdbcClient jdbc;

    public MatchRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public void insert(UUID id, UUID tid, String stage, Integer roundRobinRound, Integer knockoutRound,
                       String slotLabel, UUID homeTeamId, UUID awayTeamId, String homePlaceholder,
                       String awayPlaceholder, boolean bye) {
        jdbc.sql("""
                INSERT INTO match (id, tournament_id, stage, round_robin_round, knockout_round, slot_label,
                                   home_team_id, away_team_id, home_placeholder, away_placeholder, bye)
                VALUES (:id, :tid, :stage, :rr, :kr, :label, :home, :away, :homeP, :awayP, :bye)""")
                .param("id", id).param("tid", tid).param("stage", stage).param("rr", roundRobinRound)
                .param("kr", knockoutRound).param("label", slotLabel).param("home", homeTeamId).param("away", awayTeamId)
                .param("homeP", homePlaceholder).param("awayP", awayPlaceholder).param("bye", bye).update();
    }

    public Optional<MatchRow> find(UUID tid, UUID id) {
        return jdbc.sql("SELECT " + COLS + " FROM match WHERE tournament_id = :tid AND id = :id")
                .param("tid", tid).param("id", id).query(MatchRepository::map).optional();
    }

    public Optional<MatchRow> findForUpdate(UUID tid, UUID id) {
        return jdbc.sql("SELECT " + COLS + " FROM match WHERE tournament_id = :tid AND id = :id FOR UPDATE")
                .param("tid", tid).param("id", id).query(MatchRepository::map).optional();
    }

    public List<MatchRow> list(UUID tid) {
        return jdbc.sql("SELECT " + COLS + " FROM match WHERE tournament_id = :tid "
                        + "ORDER BY match_order NULLS LAST, "
                        + "CASE stage WHEN 'LEAGUE' THEN 1 WHEN 'KNOCKOUT' THEN 2 WHEN 'PLAYOFF' THEN 3 ELSE 4 END, "
                        + "round_robin_round NULLS LAST, knockout_round NULLS LAST, slot_label NULLS LAST, id")
                .param("tid", tid).query(MatchRepository::map).list();
    }

    public void setMatchOrder(UUID tid, UUID id, int order) {
        jdbc.sql("UPDATE match SET match_order = :order, updated_at = now() WHERE tournament_id = :tid AND id = :id")
                .param("order", order).param("tid", tid).param("id", id).update();
    }

    public boolean reschedule(UUID tid, UUID id, LocalDate date, LocalTime time, String court, String reason,
                              int expectedVersion) {
        return jdbc.sql("""
                UPDATE match SET scheduled_date = :date, scheduled_time = :time, court = :court,
                                rescheduled = true, reschedule_reason = :reason,
                                updated_at = now(), version = version + 1
                WHERE tournament_id = :tid AND id = :id AND version = :v""")
                .param("date", date == null ? null : Date.valueOf(date))
                .param("time", time == null ? null : Time.valueOf(time))
                .param("court", court)
                .param("reason", reason)
                .param("tid", tid).param("id", id).param("v", expectedVersion).update() == 1;
    }

    /** True once any match has moved past SCHEDULED - a regenerate must not silently discard recorded work. */
    public boolean anyNonScheduled(UUID tid) {
        return jdbc.sql("SELECT EXISTS (SELECT 1 FROM match WHERE tournament_id = :tid AND status <> 'SCHEDULED')")
                .param("tid", tid).query(Boolean.class).single();
    }

    public int deleteScheduled(UUID tid) {
        return jdbc.sql("DELETE FROM match WHERE tournament_id = :tid AND status = 'SCHEDULED'")
                .param("tid", tid).update();
    }

    public boolean updateSchedule(UUID tid, UUID id, LocalDate date, LocalTime time, String court, int expectedVersion) {
        return jdbc.sql("""
                UPDATE match SET scheduled_date = :date, scheduled_time = :time, court = :court,
                                updated_at = now(), version = version + 1
                WHERE tournament_id = :tid AND id = :id AND version = :v""")
                .param("date", date == null ? null : Date.valueOf(date)).param("time", time == null ? null : Time.valueOf(time))
                .param("court", court).param("tid", tid).param("id", id).param("v", expectedVersion).update() == 1;
    }

    public boolean recordWalkover(UUID tid, UUID id, String status, UUID winnerTeamId, String reason, int expectedVersion) {
        return jdbc.sql("""
                UPDATE match SET status = :status, winner_team_id = :winner, walkover_reason = :reason,
                                updated_at = now(), version = version + 1
                WHERE tournament_id = :tid AND id = :id AND version = :v""")
                .param("status", status).param("winner", winnerTeamId).param("reason", reason)
                .param("tid", tid).param("id", id).param("v", expectedVersion).update() == 1;
    }

    public boolean writeHomeWinner(UUID tid, UUID id, UUID winnerTeamId) {
        // BR-COR-07: the placeholder text is kept (not nulled) so a later reopened result can still find this
        // slot via findByPlaceholder - the view layer already prefers the resolved team name over the placeholder.
        return jdbc.sql("""
                UPDATE match SET home_team_id = :winner, updated_at = now(), version = version + 1
                WHERE tournament_id = :tid AND id = :id""")
                .param("winner", winnerTeamId).param("tid", tid).param("id", id).update() == 1;
    }

    public boolean writeAwayWinner(UUID tid, UUID id, UUID winnerTeamId) {
        return jdbc.sql("""
                UPDATE match SET away_team_id = :winner, updated_at = now(), version = version + 1
                WHERE tournament_id = :tid AND id = :id""")
                .param("winner", winnerTeamId).param("tid", tid).param("id", id).update() == 1;
    }

    /** Next-round slots whose placeholder references this match's result (e.g. "Winner R1M2"). */
    public List<MatchRow> findByPlaceholder(UUID tid, String placeholderText) {
        return jdbc.sql("SELECT " + COLS + " FROM match WHERE tournament_id = :tid "
                        + "AND (home_placeholder = :p OR away_placeholder = :p)")
                .param("tid", tid).param("p", placeholderText).query(MatchRepository::map).list();
    }

    public boolean setLineupLocked(UUID tid, UUID id) {
        return jdbc.sql("""
                UPDATE match SET status = 'LINEUPS_SET', lineup_locked_at = now(), updated_at = now(), version = version + 1
                WHERE tournament_id = :tid AND id = :id""")
                .param("tid", tid).param("id", id).update() == 1;
    }

    public void setRepeatBowlerTeam(UUID tid, UUID id, UUID teamId) {
        jdbc.sql("""
                UPDATE match SET repeat_bowler_team_id = :team, updated_at = now(), version = version + 1
                WHERE tournament_id = :tid AND id = :id""")
                .param("team", teamId).param("tid", tid).param("id", id).update();
    }

    static MatchRow map(ResultSet rs, int n) throws SQLException {
        Date date = rs.getDate("scheduled_date");
        Time time = rs.getTime("scheduled_time");
        Timestamp lineupLockedAt = rs.getTimestamp("lineup_locked_at");
        return new MatchRow((UUID) rs.getObject("id"), (UUID) rs.getObject("tournament_id"), rs.getString("stage"),
                (Integer) rs.getObject("round_robin_round"), (Integer) rs.getObject("knockout_round"),
                rs.getString("slot_label"), (UUID) rs.getObject("home_team_id"), (UUID) rs.getObject("away_team_id"),
                rs.getString("home_placeholder"), rs.getString("away_placeholder"), rs.getBoolean("bye"),
                date == null ? null : date.toLocalDate(), time == null ? null : time.toLocalTime(),
                rs.getString("court"), rs.getString("status"), (UUID) rs.getObject("winner_team_id"),
                rs.getString("walkover_reason"), (UUID) rs.getObject("repeat_bowler_team_id"),
                lineupLockedAt == null ? null : lineupLockedAt.toInstant(), rs.getInt("version"),
                (Integer) rs.getObject("match_order"), rs.getBoolean("rescheduled"), rs.getString("reschedule_reason"));
    }
}
