package com.bolibazz.auction;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Bids on one lot (LLD §B.2). The current highest bid is the highest-seq ACTIVE bid. */
@Repository
public class AuctionBidRepository {

    public record BidRow(UUID id, UUID tournamentId, UUID lotId, UUID teamId, int amount, int seq, String status,
                         UUID createdBy, Instant createdAt, Instant undoneAt, UUID undoneBy) {
    }

    private static final String COLS = """
            id, tournament_id, lot_id, team_id, amount, seq, status, created_by, created_at, undone_at, undone_by""";

    private final JdbcClient jdbc;

    public AuctionBidRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public void insert(UUID id, UUID tid, UUID lotId, UUID teamId, int amount, int seq, UUID createdBy) {
        jdbc.sql("""
                INSERT INTO auction_bid (id, tournament_id, lot_id, team_id, amount, seq, created_by)
                VALUES (:id, :tid, :lot, :team, :amount, :seq, :by)""")
                .param("id", id).param("tid", tid).param("lot", lotId).param("team", teamId).param("amount", amount)
                .param("seq", seq).param("by", createdBy).update();
    }

    public List<BidRow> listByLot(UUID tid, UUID lotId) {
        return jdbc.sql("SELECT " + COLS + " FROM auction_bid WHERE tournament_id = :tid AND lot_id = :lot ORDER BY seq")
                .param("tid", tid).param("lot", lotId).query(AuctionBidRepository::map).list();
    }

    public Optional<BidRow> highestActive(UUID tid, UUID lotId) {
        return jdbc.sql("SELECT " + COLS + " FROM auction_bid WHERE tournament_id = :tid AND lot_id = :lot"
                + " AND status = 'ACTIVE' ORDER BY seq DESC LIMIT 1")
                .param("tid", tid).param("lot", lotId).query(AuctionBidRepository::map).optional();
    }

    public int maxSeq(UUID tid, UUID lotId) {
        return jdbc.sql("SELECT COALESCE(max(seq), 0) FROM auction_bid WHERE tournament_id = :tid AND lot_id = :lot")
                .param("tid", tid).param("lot", lotId).query(Integer.class).single();
    }

    public void undo(UUID tid, UUID id, UUID undoneBy) {
        jdbc.sql("""
                UPDATE auction_bid SET status = 'UNDONE', undone_at = now(), undone_by = :by
                WHERE tournament_id = :tid AND id = :id""")
                .param("by", undoneBy).param("tid", tid).param("id", id).update();
    }

    static BidRow map(ResultSet rs, int n) throws SQLException {
        return new BidRow((UUID) rs.getObject("id"), (UUID) rs.getObject("tournament_id"), (UUID) rs.getObject("lot_id"),
                (UUID) rs.getObject("team_id"), rs.getInt("amount"), rs.getInt("seq"), rs.getString("status"),
                (UUID) rs.getObject("created_by"), ts(rs, "created_at"), ts(rs, "undone_at"),
                (UUID) rs.getObject("undone_by"));
    }

    private static Instant ts(ResultSet rs, String col) throws SQLException {
        Timestamp t = rs.getTimestamp(col);
        return t == null ? null : t.toInstant();
    }
}
