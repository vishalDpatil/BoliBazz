package com.bolibazz.scoring;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * The scoring columns on `match` (LLD §B.2 "match additions"), kept separate from fixtures' {@code MatchRepository}
 * so slice B never touches slice A's... no, module 4's fixtures code (contract §3: "so slice B leaves
 * fixtures/MatchRepository untouched").
 */
@Repository
public class ScoringMatchRepository {

    public record ScoringMatchRow(UUID id, UUID tournamentId, String stage, String slotLabel, UUID homeTeamId,
                                  UUID awayTeamId, String status, UUID winnerTeamId, UUID repeatBowlerTeamId,
                                  UUID tossWonByTeamId, String tossDecision, String currentInnings,
                                  boolean freeHitPending, String tieResolution, Integer repeatBowlerConfirmedOver,
                                  String resultType, int version, String officialSnapshotJson,
                                  Integer oversOverride, String scoringSessionId, Integer scoringCredentialVersion,
                                  UUID manOfTheMatchSquadMemberId) {

        public ScoringMatchRow(UUID id, UUID tournamentId, String stage, String slotLabel, UUID homeTeamId,
                               UUID awayTeamId, String status, UUID winnerTeamId, UUID repeatBowlerTeamId,
                               UUID tossWonByTeamId, String tossDecision, String currentInnings,
                               boolean freeHitPending, String tieResolution, Integer repeatBowlerConfirmedOver,
                               String resultType, int version, String officialSnapshotJson,
                               Integer oversOverride, String scoringSessionId, Integer scoringCredentialVersion) {
            this(id, tournamentId, stage, slotLabel, homeTeamId, awayTeamId, status, winnerTeamId,
                    repeatBowlerTeamId, tossWonByTeamId, tossDecision, currentInnings, freeHitPending,
                    tieResolution, repeatBowlerConfirmedOver, resultType, version, officialSnapshotJson,
                    oversOverride, scoringSessionId, scoringCredentialVersion, null);
        }

        /** This match's overs per side: the organizer's pre-toss reduction (BR-MAT-06) or the tournament rule. */
        public int oversLimit(com.bolibazz.tournament.rules.Rules rules) {
            return oversOverride != null ? oversOverride : rules.oversPerSide() == null ? 0 : rules.oversPerSide();
        }
    }

    private static final String COLS = """
            id, tournament_id, stage, slot_label, home_team_id, away_team_id, status, winner_team_id,
            repeat_bowler_team_id, toss_won_by_team_id, toss_decision, current_innings, free_hit_pending,
            tie_resolution, repeat_bowler_confirmed_over, result_type, version,
            official_snapshot::text AS official_snapshot_text, overs_override, scoring_session_id,
            scoring_credential_version, man_of_the_match_squad_member_id""";

    private final JdbcClient jdbc;

    public ScoringMatchRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public Optional<ScoringMatchRow> find(UUID tid, UUID matchId) {
        return jdbc.sql("SELECT " + COLS + " FROM match WHERE tournament_id = :tid AND id = :id")
                .param("tid", tid).param("id", matchId).query(ScoringMatchRepository::map).optional();
    }

    public Optional<ScoringMatchRow> findForUpdate(UUID tid, UUID matchId) {
        return jdbc.sql("SELECT " + COLS + " FROM match WHERE tournament_id = :tid AND id = :id FOR UPDATE")
                .param("tid", tid).param("id", matchId).query(ScoringMatchRepository::map).optional();
    }

    /** A scorer only ever knows their own tournament id (R1): resolve by (tournamentId, matchId), 404 on a miss. */
    public Optional<ScoringMatchRow> findForScorer(UUID scorerTournamentId, UUID matchId) {
        return find(scorerTournamentId, matchId);
    }

    public boolean recordToss(UUID tid, UUID matchId, UUID wonByTeamId, String decision, String battingTeamFirstInnings,
                              int expectedVersion) {
        return jdbc.sql("""
                UPDATE match SET status = 'LIVE', toss_won_by_team_id = :won, toss_decision = :decision,
                                current_innings = '1', result_type = NULL, updated_at = now(), version = version + 1
                WHERE tournament_id = :tid AND id = :id AND version = :v""")
                .param("won", wonByTeamId).param("decision", decision).param("tid", tid).param("id", matchId)
                .param("v", expectedVersion).update() == 1;
    }

    public boolean setStatus(UUID tid, UUID matchId, String status, int expectedVersion) {
        return jdbc.sql("""
                UPDATE match SET status = :status, updated_at = now(), version = version + 1
                WHERE tournament_id = :tid AND id = :id AND version = :v""")
                .param("status", status).param("tid", tid).param("id", matchId).param("v", expectedVersion).update() == 1;
    }

    public boolean setStatusAndCurrentInnings(UUID tid, UUID matchId, String status, String currentInnings,
                                              int expectedVersion) {
        return jdbc.sql("""
                UPDATE match SET status = :status, current_innings = :innings, updated_at = now(), version = version + 1
                WHERE tournament_id = :tid AND id = :id AND version = :v""")
                .param("status", status).param("innings", currentInnings).param("tid", tid).param("id", matchId)
                .param("v", expectedVersion).update() == 1;
    }

    public boolean setStatusAndResult(UUID tid, UUID matchId, String status, String resultType, UUID winnerTeamId,
                                      int expectedVersion) {
        return jdbc.sql("""
                UPDATE match SET status = :status, result_type = :resultType, winner_team_id = :winner,
                                updated_at = now(), version = version + 1
                WHERE tournament_id = :tid AND id = :id AND version = :v""")
                .param("status", status).param("resultType", resultType).param("winner", winnerTeamId)
                .param("tid", tid).param("id", matchId).param("v", expectedVersion).update() == 1;
    }

    public void setCurrentInnings(UUID tid, UUID matchId, String innings) {
        jdbc.sql("UPDATE match SET current_innings = :i, updated_at = now(), version = version + 1 "
                        + "WHERE tournament_id = :tid AND id = :id")
                .param("i", innings).param("tid", tid).param("id", matchId).update();
    }

    public boolean setOversOverride(UUID tid, UUID matchId, int overs, int expectedVersion) {
        return jdbc.sql("""
                UPDATE match SET overs_override = :o, updated_at = now(), version = version + 1
                WHERE tournament_id = :tid AND id = :id AND version = :v""")
                .param("o", overs).param("tid", tid).param("id", matchId).param("v", expectedVersion).update() == 1;
    }

    /** One-device claim (BR-ACC-03a); a null session releases it. Doesn't bump the version: it isn't a match change. */
    public void setScoringClaim(UUID tid, UUID matchId, String sessionId, Integer credentialVersion) {
        jdbc.sql("UPDATE match SET scoring_session_id = :s, scoring_credential_version = :c "
                        + "WHERE tournament_id = :tid AND id = :id")
                .param("s", sessionId).param("c", credentialVersion).param("tid", tid).param("id", matchId).update();
    }

    /** Serializes new scorer claims for different matches in the same tournament until commit. */
    public void lockScorerClaim(UUID tid) {
        jdbc.sql("SELECT 1 FROM pg_advisory_xact_lock(hashtext('scoring-claim'), hashtext(CAST(:tid AS text)))")
                .param("tid", tid).query(Integer.class).single();
    }

    /** Another live match this scorer login is scoring (BR-ACC-03a), as "Home v Away". */
    public Optional<String> otherScorerLiveMatch(UUID tid, UUID matchId, int credentialVersion) {
        return jdbc.sql("""
                SELECT coalesce(h.name, 'TBD') || ' v ' || coalesce(a.name, 'TBD')
                FROM match m LEFT JOIN team h ON h.id = m.home_team_id LEFT JOIN team a ON a.id = m.away_team_id
                WHERE m.tournament_id = :tid AND m.id <> :id AND m.status IN ('LIVE', 'SUPER_OVER', 'INNINGS2_SUSPENDED')
                  AND m.scoring_session_id IS NOT NULL AND m.scoring_credential_version = :c
                LIMIT 1""")
                .param("tid", tid).param("id", matchId).param("c", credentialVersion).query(String.class).optional();
    }

    public void setFreeHitPending(UUID tid, UUID matchId, boolean pending) {
        jdbc.sql("UPDATE match SET free_hit_pending = :p, updated_at = now(), version = version + 1 "
                        + "WHERE tournament_id = :tid AND id = :id")
                .param("p", pending).param("tid", tid).param("id", matchId).update();
    }

    public void setTieResolution(UUID tid, UUID matchId, String tieResolution) {
        jdbc.sql("UPDATE match SET tie_resolution = :t, updated_at = now(), version = version + 1 "
                        + "WHERE tournament_id = :tid AND id = :id")
                .param("t", tieResolution).param("tid", tid).param("id", matchId).update();
    }

    /** Every Official/abandoned/walkover result for the tournament (BR-STD-01), preserving UNDER_CORRECTION snapshots. */
    public List<ScoringMatchRow> listOfficial(UUID tid) {
        return jdbc.sql("SELECT " + COLS + " FROM match WHERE tournament_id = :tid"
                        + " AND (status IN ('OFFICIAL', 'WALKOVER', 'ABANDONED_BOTH_ABSENT')"
                        + " OR (status = 'UNDER_CORRECTION' AND official_snapshot IS NOT NULL))")
                .param("tid", tid).query(ScoringMatchRepository::map).list();
    }

    /** Official/abandoned/walkover LEAGUE-stage matches only (C-10/C-74/BR-STD-01), preserving UNDER_CORRECTION snapshots. */
    public List<ScoringMatchRow> listOfficialLeague(UUID tid) {
        return jdbc.sql("SELECT " + COLS + " FROM match WHERE tournament_id = :tid AND stage = 'LEAGUE'"
                        + " AND (status IN ('OFFICIAL', 'WALKOVER', 'ABANDONED_BOTH_ABSENT')"
                        + " OR (status = 'UNDER_CORRECTION' AND official_snapshot IS NOT NULL))")
                .param("tid", tid).query(ScoringMatchRepository::map).list();
    }

    public void setOfficialSnapshot(UUID tid, UUID matchId, String snapshotJson) {
        jdbc.sql("UPDATE match SET official_snapshot = CAST(:snap AS jsonb) WHERE tournament_id = :tid AND id = :id")
                .param("snap", snapshotJson).param("tid", tid).param("id", matchId).update();
    }

    public List<ScoringMatchRow> listByStage(UUID tid, String stage) {
        return jdbc.sql("SELECT " + COLS + " FROM match WHERE tournament_id = :tid AND stage = :stage")
                .param("tid", tid).param("stage", stage).query(ScoringMatchRepository::map).list();
    }

    public void setRepeatBowlerConfirmedOver(UUID tid, UUID matchId, Integer overNumber) {
        jdbc.sql("UPDATE match SET repeat_bowler_confirmed_over = :o, updated_at = now(), version = version + 1 "
                        + "WHERE tournament_id = :tid AND id = :id")
                .param("o", overNumber).param("tid", tid).param("id", matchId).update();
    }

    public void clearRepeatBowlerConfirmedOver(UUID tid, UUID matchId) {
        jdbc.sql("UPDATE match SET repeat_bowler_confirmed_over = NULL, updated_at = now(), version = version + 1 "
                        + "WHERE tournament_id = :tid AND id = :id")
                .param("tid", tid).param("id", matchId).update();
    }

    public void setResultAndTieResolution(UUID tid, UUID matchId, String resultType, String tieResolution,
                                          UUID winnerTeamId) {
        jdbc.sql("""
                UPDATE match SET result_type = :resultType, tie_resolution = :tieResolution, winner_team_id = :winner,
                                updated_at = now(), version = version + 1
                WHERE tournament_id = :tid AND id = :id""")
                .param("resultType", resultType).param("tieResolution", tieResolution)
                .param("winner", winnerTeamId).param("tid", tid).param("id", matchId).update();
    }

    /** Transitions a tied match into SUPER_OVER waiting for player nominations (current_innings cleared). */
    public void enterSuperOverWaitingForNomination(UUID tid, UUID matchId) {
        jdbc.sql("""
                UPDATE match SET status = 'SUPER_OVER', current_innings = NULL, free_hit_pending = false,
                                tie_resolution = 'SUPER_OVER', result_type = 'SUPER_OVER', winner_team_id = NULL,
                                repeat_bowler_confirmed_over = NULL, updated_at = now(), version = version + 1
                WHERE tournament_id = :tid AND id = :id""")
                .param("tid", tid).param("id", matchId).update();
    }

    public boolean setManOfTheMatch(UUID tid, UUID matchId, UUID squadMemberId, int expectedVersion) {
        return jdbc.sql("""
                UPDATE match SET man_of_the_match_squad_member_id = :mom, updated_at = now(), version = version + 1
                WHERE tournament_id = :tid AND id = :id AND version = :v""")
                .param("mom", squadMemberId).param("tid", tid).param("id", matchId).param("v", expectedVersion)
                .update() == 1;
    }

    static ScoringMatchRow map(ResultSet rs, int n) throws SQLException {
        Integer confirmedOver = (Integer) rs.getObject("repeat_bowler_confirmed_over");
        return new ScoringMatchRow((UUID) rs.getObject("id"), (UUID) rs.getObject("tournament_id"), rs.getString("stage"),
                rs.getString("slot_label"), (UUID) rs.getObject("home_team_id"), (UUID) rs.getObject("away_team_id"),
                rs.getString("status"), (UUID) rs.getObject("winner_team_id"), (UUID) rs.getObject("repeat_bowler_team_id"),
                (UUID) rs.getObject("toss_won_by_team_id"), rs.getString("toss_decision"), rs.getString("current_innings"),
                rs.getBoolean("free_hit_pending"), rs.getString("tie_resolution"), confirmedOver,
                rs.getString("result_type"), rs.getInt("version"), rs.getString("official_snapshot_text"),
                (Integer) rs.getObject("overs_override"), rs.getString("scoring_session_id"),
                (Integer) rs.getObject("scoring_credential_version"),
                (UUID) rs.getObject("man_of_the_match_squad_member_id"));
    }
}
