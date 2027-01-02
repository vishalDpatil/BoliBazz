package com.bolibazz.auction;

import com.bolibazz.auction.rules.AuctionState.Remaining;
import com.bolibazz.registration.rules.PoolFeasibilityChecker.Role;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** One bidding opportunity for one player in one round (LLD §B.2). */
@Repository
public class AuctionLotRepository {

    public record LotRow(UUID id, UUID tournamentId, UUID applicantId, int round, String role, int openingPrice,
                         String priceGroupName, int drawSeq, String status, Instant closedAt) {
    }

    private static final String COLS = """
            id, tournament_id, applicant_id, round, role, opening_price, price_group_name, draw_seq, status, closed_at""";

    private final JdbcClient jdbc;

    public AuctionLotRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** Keep the original opening price and draw order even if the price group changes. */
    public List<Remaining> roundTwoPool(UUID tid) {
        return jdbc.sql("""
                SELECT l.applicant_id, a.name, l.role, l.opening_price, l.price_group_name
                FROM auction_lot l
                JOIN applicant a ON a.tournament_id = l.tournament_id AND a.id = l.applicant_id
                WHERE l.tournament_id = :tid AND l.round = 1 AND l.status = 'UNSOLD'
                  AND NOT EXISTS (
                      SELECT 1 FROM auction_lot r WHERE r.tournament_id = l.tournament_id
                      AND r.applicant_id = l.applicant_id AND r.round = 2)
                ORDER BY l.draw_seq
                """).param("tid", tid)
                .query((rs, n) -> new Remaining(
                        rs.getObject(1, UUID.class), rs.getString(2),
                        Role.valueOf(rs.getString(3)),
                        rs.getInt(4), rs.getString(5))).list();
    }

    public void insert(UUID id, UUID tid, UUID applicantId, int round, String role, int openingPrice,
                       String priceGroupName, int drawSeq) {
        jdbc.sql("""
                INSERT INTO auction_lot (id, tournament_id, applicant_id, round, role, opening_price,
                                          price_group_name, draw_seq)
                VALUES (:id, :tid, :applicant, :round, :role, :price, :group, :seq)""")
                .param("id", id).param("tid", tid).param("applicant", applicantId).param("round", round)
                .param("role", role).param("price", openingPrice).param("group", priceGroupName).param("seq", drawSeq)
                .update();
    }

    public Optional<LotRow> find(UUID tid, UUID id) {
        return jdbc.sql("SELECT " + COLS + " FROM auction_lot WHERE tournament_id = :tid AND id = :id")
                .param("tid", tid).param("id", id).query(AuctionLotRepository::map).optional();
    }

    public Optional<LotRow> findForUpdate(UUID tid, UUID id) {
        return jdbc.sql("SELECT " + COLS + " FROM auction_lot WHERE tournament_id = :tid AND id = :id FOR UPDATE")
                .param("tid", tid).param("id", id).query(AuctionLotRepository::map).optional();
    }

    public List<LotRow> listByRound(UUID tid, int round) {
        return jdbc.sql("SELECT " + COLS + " FROM auction_lot WHERE tournament_id = :tid AND round = :round ORDER BY draw_seq")
                .param("tid", tid).param("round", round).query(AuctionLotRepository::map).list();
    }

    public List<LotRow> listByStatus(UUID tid, String status) {
        return jdbc.sql("SELECT " + COLS + " FROM auction_lot WHERE tournament_id = :tid AND status = :s ORDER BY draw_seq")
                .param("tid", tid).param("s", status).query(AuctionLotRepository::map).list();
    }

    public List<LotRow> listByTournament(UUID tid) {
        return jdbc.sql("SELECT " + COLS + " FROM auction_lot WHERE tournament_id = :tid ORDER BY round, draw_seq")
                .param("tid", tid).query(AuctionLotRepository::map).list();
    }

    /** Applicants who already have a lot in this round (BR-RND-03: one opportunity per round). */
    public Set<UUID> applicantIdsDrawnInRound(UUID tid, int round) {
        return listByRound(tid, round).stream().map(LotRow::applicantId).collect(Collectors.toSet());
    }

    public int maxDrawSeq(UUID tid, int round) {
        return jdbc.sql("SELECT COALESCE(max(draw_seq), 0) FROM auction_lot WHERE tournament_id = :tid AND round = :round")
                .param("tid", tid).param("round", round).query(Integer.class).single();
    }

    public void close(UUID tid, UUID id, String status) {
        jdbc.sql("UPDATE auction_lot SET status = :s, closed_at = now() WHERE tournament_id = :tid AND id = :id")
                .param("s", status).param("tid", tid).param("id", id).update();
    }

    /** Re-opens an UNSOLD lot in the same round so the active group sells all unsold players before advancing. */
    public void reopen(UUID tid, UUID id, int drawSeq) {
        jdbc.sql("""
                UPDATE auction_lot SET status = 'OPEN', closed_at = NULL, draw_seq = :seq
                WHERE tournament_id = :tid AND id = :id AND status = 'UNSOLD'""")
                .param("seq", drawSeq).param("tid", tid).param("id", id).update();
    }

    static LotRow map(ResultSet rs, int n) throws SQLException {
        return new LotRow((UUID) rs.getObject("id"), (UUID) rs.getObject("tournament_id"),
                (UUID) rs.getObject("applicant_id"), rs.getInt("round"), rs.getString("role"),
                rs.getInt("opening_price"), rs.getString("price_group_name"), rs.getInt("draw_seq"),
                rs.getString("status"), ts(rs, "closed_at"));
    }

    private static Instant ts(ResultSet rs, String col) throws SQLException {
        Timestamp t = rs.getTimestamp(col);
        return t == null ? null : t.toInstant();
    }
}
