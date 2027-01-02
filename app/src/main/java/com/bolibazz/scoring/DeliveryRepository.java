package com.bolibazz.scoring;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** `delivery` rows: one per legal or illegal ball, every innings and every Super Over (LLD §B.2, P-58). */
@Repository
public class DeliveryRepository {

    public record DeliveryRow(UUID id, UUID tournamentId, UUID matchId, String innings, int overNumber,
                              int ballInOver, int sequence, UUID bowlerSquadMemberId, UUID strikerSquadMemberId,
                              UUID nonStrikerSquadMemberId, String outcome, int runsBatter, int runsExtra,
                              boolean isLegal, boolean freeHit, UUID dismissedSquadMemberId, String dismissalType,
                              boolean repeatBowlerConfirmed, boolean voided, Instant createdAt, String enteredBy,
                              UUID fielderSquadMemberId, boolean keepStrike) {
        public DeliveryRow(UUID id, UUID tournamentId, UUID matchId, String innings, int overNumber,
                              int ballInOver, int sequence, UUID bowlerSquadMemberId, UUID strikerSquadMemberId,
                              UUID nonStrikerSquadMemberId, String outcome, int runsBatter, int runsExtra,
                              boolean isLegal, boolean freeHit, UUID dismissedSquadMemberId, String dismissalType,
                              boolean repeatBowlerConfirmed, boolean voided, Instant createdAt, String enteredBy,
                              UUID fielderSquadMemberId) {
            this(id, tournamentId, matchId, innings, overNumber, ballInOver, sequence, bowlerSquadMemberId,
                    strikerSquadMemberId, nonStrikerSquadMemberId, outcome, runsBatter, runsExtra, isLegal, freeHit,
                    dismissedSquadMemberId, dismissalType, repeatBowlerConfirmed, voided, createdAt, enteredBy,
                    fielderSquadMemberId, false);
        }

        public DeliveryRow(UUID id, UUID tournamentId, UUID matchId, String innings, int overNumber,
                              int ballInOver, int sequence, UUID bowlerSquadMemberId, UUID strikerSquadMemberId,
                              UUID nonStrikerSquadMemberId, String outcome, int runsBatter, int runsExtra,
                              boolean isLegal, boolean freeHit, UUID dismissedSquadMemberId, String dismissalType,
                              boolean repeatBowlerConfirmed, boolean voided, Instant createdAt, String enteredBy) {
            this(id, tournamentId, matchId, innings, overNumber, ballInOver, sequence, bowlerSquadMemberId,
                    strikerSquadMemberId, nonStrikerSquadMemberId, outcome, runsBatter, runsExtra, isLegal, freeHit,
                    dismissedSquadMemberId, dismissalType, repeatBowlerConfirmed, voided, createdAt, enteredBy, null, false);
        }
    }

    private static final String COLS = """
            id, tournament_id, match_id, innings, over_number, ball_in_over, sequence, bowler_squad_member_id,
            striker_squad_member_id, non_striker_squad_member_id, outcome, runs_batter, runs_extra, is_legal,
            free_hit, dismissed_squad_member_id, dismissal_type, repeat_bowler_confirmed, voided, created_at, entered_by,
            fielder_squad_member_id, keep_strike""";

    private final JdbcClient jdbc;

    public DeliveryRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public int nextSequence(UUID tid, UUID matchId, String innings) {
        Integer max = jdbc.sql("SELECT MAX(sequence) FROM delivery WHERE tournament_id = :tid AND match_id = :m AND innings = :i")
                .param("tid", tid).param("m", matchId).param("i", innings).query(Integer.class).optional().orElse(null);
        return max == null ? 1 : max + 1;
    }

    public void insert(UUID id, UUID tid, UUID matchId, String innings, int overNumber, int ballInOver, int sequence,
                       UUID bowlerSquadMemberId, UUID strikerSquadMemberId, UUID nonStrikerSquadMemberId,
                       String outcome, int runsBatter, int runsExtra, boolean isLegal, boolean freeHit,
                       UUID dismissedSquadMemberId, String dismissalType, boolean repeatBowlerConfirmed, String enteredBy, UUID fielderSquadMemberId) {
        insert(id, tid, matchId, innings, overNumber, ballInOver, sequence, bowlerSquadMemberId, strikerSquadMemberId,
                nonStrikerSquadMemberId, outcome, runsBatter, runsExtra, isLegal, freeHit, dismissedSquadMemberId,
                dismissalType, repeatBowlerConfirmed, enteredBy, fielderSquadMemberId, false);
    }

    public void insert(UUID id, UUID tid, UUID matchId, String innings, int overNumber, int ballInOver, int sequence,
                       UUID bowlerSquadMemberId, UUID strikerSquadMemberId, UUID nonStrikerSquadMemberId,
                       String outcome, int runsBatter, int runsExtra, boolean isLegal, boolean freeHit,
                       UUID dismissedSquadMemberId, String dismissalType, boolean repeatBowlerConfirmed, String enteredBy,
                       UUID fielderSquadMemberId, boolean keepStrike) {
        jdbc.sql("""
                INSERT INTO delivery (id, tournament_id, match_id, innings, over_number, ball_in_over, sequence,
                                      bowler_squad_member_id, striker_squad_member_id, non_striker_squad_member_id,
                                      outcome, runs_batter, runs_extra, is_legal, free_hit, dismissed_squad_member_id,
                                      dismissal_type, repeat_bowler_confirmed, entered_by, fielder_squad_member_id, keep_strike)
                VALUES (:id, :tid, :match, :innings, :over, :ball, :seq, :bowler, :striker, :nonStriker, :outcome,
                        :runsBatter, :runsExtra, :legal, :freeHit, :dismissed, :dismissalType, :confirmed, :enteredBy, :fielder, :keepStrike)""")
                .param("id", id).param("tid", tid).param("match", matchId).param("innings", innings)
                .param("over", overNumber).param("ball", ballInOver).param("seq", sequence)
                .param("bowler", bowlerSquadMemberId).param("striker", strikerSquadMemberId)
                .param("nonStriker", nonStrikerSquadMemberId).param("outcome", outcome)
                .param("runsBatter", runsBatter).param("runsExtra", runsExtra).param("legal", isLegal)
                .param("freeHit", freeHit).param("dismissed", dismissedSquadMemberId)
                .param("fielder", fielderSquadMemberId).param("keepStrike", keepStrike)
                .param("dismissalType", dismissalType).param("confirmed", repeatBowlerConfirmed).param("enteredBy", enteredBy).update();
    }

    public Optional<DeliveryRow> find(UUID tid, UUID id) {
        return jdbc.sql("SELECT " + COLS + " FROM delivery WHERE tournament_id = :tid AND id = :id")
                .param("tid", tid).param("id", id).query(DeliveryRepository::map).optional();
    }

    /** Every delivery for the match, in play order, across every innings and Super Over (P-58). */
    public List<DeliveryRow> byMatch(UUID tid, UUID matchId) {
        return jdbc.sql("SELECT " + COLS + " FROM delivery WHERE tournament_id = :tid AND match_id = :m "
                        + "ORDER BY innings, sequence")
                .param("tid", tid).param("m", matchId).query(DeliveryRepository::map).list();
    }

    public List<DeliveryRow> byMatchAndInnings(UUID tid, UUID matchId, String innings) {
        return jdbc.sql("SELECT " + COLS + " FROM delivery WHERE tournament_id = :tid AND match_id = :m AND innings = :i "
                        + "ORDER BY sequence")
                .param("tid", tid).param("m", matchId).param("i", innings).query(DeliveryRepository::map).list();
    }

    public void markVoided(UUID tid, UUID deliveryId) {
        jdbc.sql("UPDATE delivery SET voided = true WHERE tournament_id = :tid AND id = :id")
                .param("tid", tid).param("id", deliveryId).update();
    }

    public void markVoidedFrom(UUID tid, UUID matchId, String innings, int fromSequence) {
        jdbc.sql("""
                UPDATE delivery SET voided = true
                WHERE tournament_id = :tid AND match_id = :m AND innings = :i AND sequence >= :seq""")
                .param("tid", tid).param("m", matchId).param("i", innings).param("seq", fromSequence).update();
    }

    public void applyCorrection(UUID tid, UUID deliveryId, String outcome, int runsBatter, int runsExtra,
                                boolean isLegal, UUID dismissedSquadMemberId, String dismissalType) {
        jdbc.sql("""
                UPDATE delivery SET outcome = :outcome, runs_batter = :runsBatter, runs_extra = :runsExtra,
                                    fielder_squad_member_id = CASE WHEN dismissal_type = :dismissalType
                                        THEN fielder_squad_member_id ELSE NULL END,
                                    is_legal = :legal, dismissed_squad_member_id = :dismissed, dismissal_type = :dismissalType
                WHERE tournament_id = :tid AND id = :id""")
                .param("outcome", outcome).param("runsBatter", runsBatter).param("runsExtra", runsExtra)
                .param("legal", isLegal).param("dismissed", dismissedSquadMemberId).param("dismissalType", dismissalType)
                .param("tid", tid).param("id", deliveryId).update();
    }

    static DeliveryRow map(ResultSet rs, int n) throws SQLException {
        return new DeliveryRow((UUID) rs.getObject("id"), (UUID) rs.getObject("tournament_id"),
                (UUID) rs.getObject("match_id"), rs.getString("innings"), rs.getInt("over_number"),
                rs.getInt("ball_in_over"), rs.getInt("sequence"), (UUID) rs.getObject("bowler_squad_member_id"),
                (UUID) rs.getObject("striker_squad_member_id"), (UUID) rs.getObject("non_striker_squad_member_id"),
                rs.getString("outcome"), rs.getInt("runs_batter"), rs.getInt("runs_extra"), rs.getBoolean("is_legal"),
                rs.getBoolean("free_hit"), (UUID) rs.getObject("dismissed_squad_member_id"), rs.getString("dismissal_type"),
                rs.getBoolean("repeat_bowler_confirmed"), rs.getBoolean("voided"), rs.getTimestamp("created_at").toInstant(), rs.getString("entered_by"),
                (UUID) rs.getObject("fielder_squad_member_id"), rs.getBoolean("keep_strike"));
    }
}
