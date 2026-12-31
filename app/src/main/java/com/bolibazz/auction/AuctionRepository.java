package com.bolibazz.auction;

import java.sql.Array;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** One row per tournament, created at auction start (LLD §B.2). */
@Repository
public class AuctionRepository {

    public record AuctionRow(UUID tournamentId, String status, int round, List<String> setOrder, String currentRole,
                             UUID currentLotId, int topupsUsed, Instant startedAt, Instant finishedAt, int version) {
    }

    private static final String COLS = """
            tournament_id, status, round, set_order, current_role_name, current_lot_id, topups_used, started_at,
            finished_at, version""";

    private final JdbcClient jdbc;

    public AuctionRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public void insert(UUID tid) {
        jdbc.sql("INSERT INTO auction (tournament_id) VALUES (:tid)").param("tid", tid).update();
    }

    public Optional<AuctionRow> find(UUID tid) {
        return jdbc.sql("SELECT " + COLS + " FROM auction WHERE tournament_id = :tid")
                .param("tid", tid).query(AuctionRepository::map).optional();
    }

    /** Locks the row for the rest of the transaction: serializes every write for the tournament (P-43). */
    public Optional<AuctionRow> findForUpdate(UUID tid) {
        return jdbc.sql("SELECT " + COLS + " FROM auction WHERE tournament_id = :tid FOR UPDATE")
                .param("tid", tid).query(AuctionRepository::map).optional();
    }

    /** SET_DRAWN: records the newly drawn role in set_order and makes it current. */
    public void setOrder(UUID tid, List<String> setOrder, String currentRole) {
        jdbc.sql("""
                UPDATE auction SET set_order = CAST(:order AS text[]), current_role_name = :role, version = version + 1
                WHERE tournament_id = :tid""")
                .param("order", pgArray(setOrder)).param("role", currentRole).param("tid", tid).update();
    }

    public void openLot(UUID tid, UUID lotId) {
        jdbc.sql("UPDATE auction SET current_lot_id = :lot, version = version + 1 WHERE tournament_id = :tid")
                .param("lot", lotId).param("tid", tid).update();
    }

    public void closeLot(UUID tid) {
        jdbc.sql("UPDATE auction SET current_lot_id = NULL, version = version + 1 WHERE tournament_id = :tid")
                .param("tid", tid).update();
    }

    /** ROUND_2_STARTED: round 1 -> round 2, the set order and current role reset for the new round. */
    public void startRound2(UUID tid) {
        jdbc.sql("""
                UPDATE auction SET round = 2, set_order = '{}', current_role_name = NULL, version = version + 1
                WHERE tournament_id = :tid""").param("tid", tid).update();
    }

    public void pause(UUID tid) {
        jdbc.sql("""
                UPDATE auction SET status = 'PAUSED', version = version + 1
                WHERE tournament_id = :tid AND status = 'RUNNING'""").param("tid", tid).update();
    }

    public void resume(UUID tid) {
        jdbc.sql("""
                UPDATE auction SET status = 'RUNNING', version = version + 1
                WHERE tournament_id = :tid AND status = 'PAUSED'""").param("tid", tid).update();
    }

    public void finish(UUID tid) {
        jdbc.sql("""
                UPDATE auction SET status = 'FINISHED', finished_at = now(), version = version + 1
                WHERE tournament_id = :tid""").param("tid", tid).update();
    }

    public void requireDrawClosed(UUID tid) {
        boolean open = jdbc.sql("""
                SELECT active FROM captain_draw WHERE tournament_id = :tid ORDER BY version DESC LIMIT 1
                """).param("tid", tid).query(Boolean.class).optional().orElse(false);
        if (open) {
            throw com.bolibazz.shared.ApiException.unprocessable("DRAW_ACTIVE",
                    "Finish or close the chitthi draw first.");
        }
    }

    /** Deletes all mutable auction/squad/purse state in FK order so a fresh auction can start. */
    public void resetAuctionData(UUID tid) {
        jdbc.sql("DELETE FROM captain_draw_invite WHERE tournament_id = :tid").param("tid", tid).update();
        jdbc.sql("DELETE FROM captain_draw WHERE tournament_id = :tid").param("tid", tid).update();
        jdbc.sql("DELETE FROM purse_entry WHERE tournament_id = :tid").param("tid", tid).update();
        jdbc.sql("DELETE FROM topup_activation WHERE tournament_id = :tid").param("tid", tid).update();
        jdbc.sql("DELETE FROM squad_member WHERE tournament_id = :tid").param("tid", tid).update();
        jdbc.sql("DELETE FROM auction_bid WHERE tournament_id = :tid").param("tid", tid).update();
        jdbc.sql("UPDATE auction SET current_lot_id = NULL WHERE tournament_id = :tid").param("tid", tid).update();
        jdbc.sql("DELETE FROM auction_lot WHERE tournament_id = :tid").param("tid", tid).update();
        jdbc.sql("DELETE FROM auction WHERE tournament_id = :tid").param("tid", tid).update();
    }

    /** Bumps the version only, for a write that changes no other auction column (a bid, an undo, an automatic sale). */
    public void touch(UUID tid) {
        jdbc.sql("UPDATE auction SET version = version + 1 WHERE tournament_id = :tid").param("tid", tid).update();
    }

    public void incrementTopupsUsed(UUID tid) {
        jdbc.sql("UPDATE auction SET topups_used = topups_used + 1, version = version + 1 WHERE tournament_id = :tid")
                .param("tid", tid).update();
    }

    private static String pgArray(List<String> values) {
        return values.stream().collect(Collectors.joining(",", "{", "}"));
    }

    static AuctionRow map(ResultSet rs, int n) throws SQLException {
        return new AuctionRow((UUID) rs.getObject("tournament_id"), rs.getString("status"), rs.getInt("round"),
                stringList(rs.getArray("set_order")), rs.getString("current_role_name"),
                (UUID) rs.getObject("current_lot_id"), rs.getInt("topups_used"),
                ts(rs, "started_at"), ts(rs, "finished_at"), rs.getInt("version"));
    }

    private static List<String> stringList(Array a) throws SQLException {
        if (a == null) {
            return List.of();
        }
        Object[] values = (Object[]) a.getArray();
        return Arrays.stream(values).map(String::valueOf).toList();
    }

    private static Instant ts(ResultSet rs, String col) throws SQLException {
        Timestamp t = rs.getTimestamp(col);
        return t == null ? null : t.toInstant();
    }
}
