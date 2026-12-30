package com.bolibazz.tournament;

import com.bolibazz.tournament.rules.Rules;
import java.sql.Array;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class RulesRepository {

    public record Versioned(Rules rules, int version) {
    }

    private static final String COLS = """
            format, team_count, squad_size, playing_side, bat_min, bat_max, bowl_min, bowl_max, ar_min, ar_max,
            purse, base_price, min_increment, topup_fee_inr, topup_points, topup_max, overs_per_side,
            bowling_pattern_type, bowling_pattern, last_batter_plays_alone, solo_run_counting, free_hit, tie_policy,
            points_win, points_tie, points_no_result, points_loss, tie_breakers, round_robin, playoff_format,
            registration_fee_inr, refund_before_auction, refund_after_auction_start, refund_released_unapproved,
            photo_required, mvp_points_run, mvp_points_wicket, mvp_points_dot, outlook_threshold_pct,
            require_organizer_result_approval""";

    private static final String VALUES = """
            :format, :teamCount, :squadSize, :playingSide, :batMin, :batMax, :bowlMin, :bowlMax, :arMin, :arMax,
            :purse, :basePrice, :minIncrement, :topupFeeInr, :topupPoints, :topupMax, :oversPerSide,
            :bowlingPatternType, CAST(:bowlingPattern AS int[]), :lastBatterPlaysAlone, :soloRunCounting, :freeHit,
            :tiePolicy, :pointsWin, :pointsTie, :pointsNoResult, :pointsLoss, CAST(:tieBreakers AS text[]),
            :roundRobin, :playoffFormat, :registrationFeeInr, :refundBeforeAuction, :refundAfterAuctionStart,
            :refundReleasedUnapproved, :photoRequired, :mvpPointsRun, :mvpPointsWicket, :mvpPointsDot,
            :outlookThresholdPct, :requireOrganizerResultApproval""";

    private final JdbcClient jdbc;

    public RulesRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public void insert(UUID tournamentId, Rules r) {
        bind(jdbc.sql("INSERT INTO tournament_rules (tournament_id, " + COLS + ") VALUES (:tid, " + VALUES + ")"), r)
                .param("tid", tournamentId).update();
    }

    public Optional<Versioned> find(UUID tournamentId) {
        return jdbc.sql("SELECT " + COLS + ", version FROM tournament_rules WHERE tournament_id = :tid")
                .param("tid", tournamentId)
                .query((rs, n) -> new Versioned(map(rs), rs.getInt("version"))).optional();
    }

    /** Optimistic update: returns false if someone else saved first. */
    public boolean update(UUID tournamentId, Rules r, int expectedVersion) {
        return bind(jdbc.sql("UPDATE tournament_rules SET (" + COLS + ") = (" + VALUES + "), version = version + 1"
                        + " WHERE tournament_id = :tid AND version = :v"), r)
                .param("tid", tournamentId).param("v", expectedVersion).update() == 1;
    }

    private static JdbcClient.StatementSpec bind(JdbcClient.StatementSpec s, Rules r) {
        return s.param("format", name(r.format()))
                .param("teamCount", r.teamCount()).param("squadSize", r.squadSize()).param("playingSide", r.playingSide())
                .param("batMin", r.batMin()).param("batMax", r.batMax())
                .param("bowlMin", r.bowlMin()).param("bowlMax", r.bowlMax())
                .param("arMin", r.arMin()).param("arMax", r.arMax())
                .param("purse", r.purse()).param("basePrice", r.basePrice()).param("minIncrement", r.minIncrement())
                .param("topupFeeInr", r.topupFeeInr()).param("topupPoints", r.topupPoints()).param("topupMax", r.topupMax())
                .param("oversPerSide", r.oversPerSide()).param("bowlingPatternType", name(r.bowlingPatternType()))
                .param("bowlingPattern", r.bowlingPatternType() == Rules.BowlingPatternType.CUSTOM
                        ? pgArray(r.bowlingPattern()) : null)
                .param("lastBatterPlaysAlone", r.lastBatterPlaysAlone())
                .param("soloRunCounting", name(r.soloRunCounting())).param("freeHit", r.freeHit())
                .param("tiePolicy", name(r.tiePolicy()))
                .param("pointsWin", r.pointsWin()).param("pointsTie", r.pointsTie())
                .param("pointsNoResult", r.pointsNoResult()).param("pointsLoss", r.pointsLoss())
                .param("tieBreakers", pgArray(r.tieBreakers()))
                .param("roundRobin", name(r.roundRobin())).param("playoffFormat", name(r.playoffFormat()))
                .param("registrationFeeInr", r.registrationFeeInr())
                .param("refundBeforeAuction", name(r.refundBeforeAuction()))
                .param("refundAfterAuctionStart", name(r.refundAfterAuctionStart()))
                .param("refundReleasedUnapproved", name(r.refundReleasedUnapproved()))
                .param("photoRequired", r.photoRequired())
                .param("mvpPointsRun", r.mvpPointsRun()).param("mvpPointsWicket", r.mvpPointsWicket())
                .param("mvpPointsDot", r.mvpPointsDot()).param("outlookThresholdPct", r.outlookThresholdPct())
                .param("requireOrganizerResultApproval", !Boolean.FALSE.equals(r.requireOrganizerResultApproval()));
    }

    private static String name(Enum<?> e) {
        return e == null ? null : e.name();
    }

    /** Values are validated ints or fixed enum-like words, so a simple literal is safe here. */
    private static String pgArray(List<?> values) {
        if (values == null) {
            return null;
        }
        return values.stream().map(String::valueOf).collect(Collectors.joining(",", "{", "}"));
    }

    static Rules map(ResultSet rs) throws SQLException {
        return new Rules(
                Rules.Format.valueOf(rs.getString("format")),
                rs.getInt("team_count"), rs.getInt("squad_size"), rs.getInt("playing_side"),
                rs.getInt("bat_min"), rs.getInt("bat_max"), rs.getInt("bowl_min"), rs.getInt("bowl_max"),
                rs.getInt("ar_min"), rs.getInt("ar_max"),
                rs.getInt("purse"), rs.getInt("base_price"), rs.getInt("min_increment"),
                rs.getInt("topup_fee_inr"), rs.getInt("topup_points"), rs.getInt("topup_max"),
                rs.getInt("overs_per_side"), Rules.BowlingPatternType.valueOf(rs.getString("bowling_pattern_type")),
                intList(rs.getArray("bowling_pattern")),
                rs.getBoolean("last_batter_plays_alone"), Rules.SoloRunCounting.valueOf(rs.getString("solo_run_counting")),
                rs.getBoolean("free_hit"), Rules.TiePolicy.valueOf(rs.getString("tie_policy")),
                rs.getInt("points_win"), rs.getInt("points_tie"), rs.getInt("points_no_result"), rs.getInt("points_loss"),
                stringList(rs.getArray("tie_breakers")),
                Rules.RoundRobin.valueOf(rs.getString("round_robin")), Rules.PlayoffFormat.valueOf(rs.getString("playoff_format")),
                rs.getInt("registration_fee_inr"), Rules.Refund.valueOf(rs.getString("refund_before_auction")),
                Rules.Refund.valueOf(rs.getString("refund_after_auction_start")),
                Rules.Refund.valueOf(rs.getString("refund_released_unapproved")), rs.getBoolean("photo_required"),
                rs.getInt("mvp_points_run"), rs.getInt("mvp_points_wicket"), rs.getInt("mvp_points_dot"),
                rs.getInt("outlook_threshold_pct"), rs.getBoolean("require_organizer_result_approval"));
    }

    private static List<Integer> intList(Array a) throws SQLException {
        if (a == null) {
            return null;
        }
        Object[] values = (Object[]) a.getArray();
        return Arrays.stream(values).map(v -> ((Number) v).intValue()).toList();
    }

    private static List<String> stringList(Array a) throws SQLException {
        Object[] values = (Object[]) a.getArray();
        return Arrays.stream(values).map(String::valueOf).toList();
    }
}
