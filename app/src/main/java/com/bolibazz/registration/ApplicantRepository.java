package com.bolibazz.registration;

import com.bolibazz.registration.rules.PoolFeasibilityChecker;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Applications, one row per lifecycle (LLD 07 §3.1). Every method takes the tournament ID (BR-ACC-02). */
@Repository
public class ApplicantRepository {

    public record ApplicantRow(UUID id, UUID tournamentId, String name, String phone, boolean declaredBatting,
                               boolean declaredBowling, String submittedBy, UUID photoImageId, String status,
                               Instant paymentVerifiedAt, UUID paymentVerifiedBy, String approvedRole,
                               Instant approvedAt, UUID approvedBy, UUID priceGroupId, Instant closedAt,
                               UUID closedBy, String closedReason, Instant createdAt, int version, String jerseySize,
                               boolean isCaptain) {
        public ApplicantRow(UUID id, UUID tournamentId, String name, String phone, boolean declaredBatting,
                            boolean declaredBowling, String submittedBy, UUID photoImageId, String status,
                            Instant paymentVerifiedAt, UUID paymentVerifiedBy, String approvedRole,
                            Instant approvedAt, UUID approvedBy, UUID priceGroupId, Instant closedAt,
                            UUID closedBy, String closedReason, Instant createdAt, int version, String jerseySize) {
            this(id, tournamentId, name, phone, declaredBatting, declaredBowling, submittedBy, photoImageId, status,
                    paymentVerifiedAt, paymentVerifiedBy, approvedRole, approvedAt, approvedBy, priceGroupId, closedAt,
                    closedBy, closedReason, createdAt, version, jerseySize, false);
        }
    }

    private static final String COLS = """
            id, tournament_id, name, phone, declared_batting, declared_bowling, submitted_by, photo_image_id,
            status, payment_verified_at, payment_verified_by, approved_role, approved_at, approved_by,
            price_group_id, closed_at, closed_by, closed_reason, created_at, version, jersey_size, is_captain""";

    private final JdbcClient jdbc;

    public ApplicantRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public void insert(UUID id, UUID tid, String name, String phone, boolean declaredBatting, boolean declaredBowling,
                       String submittedBy, String jerseySize) {
        jdbc.sql("""
                INSERT INTO applicant (id, tournament_id, name, phone, declared_batting, declared_bowling, submitted_by, jersey_size)
                VALUES (:id, :tid, :name, :phone, :bat, :bowl, :by, :jersey)""")
                .param("id", id).param("tid", tid).param("name", name).param("phone", phone)
                .param("bat", declaredBatting).param("bowl", declaredBowling).param("by", submittedBy)
                .param("jersey", jerseySize).update();
    }

    /** BR-WDR-01. Preserve both the original allocation and the compensating purse entry. */
    public void releasePreAuctionCaptain(UUID tid, UUID applicantId, UUID entryId) {
        jdbc.sql("""
                WITH withdrawn AS (
                    UPDATE squad_member SET status = 'WITHDRAWN', withdrawn_at = now(),
                        withdrawn_reason = 'Withdrew before auction'
                    WHERE tournament_id = :tid AND applicant_id = :applicant AND acquired_via = 'CAPTAIN'
                        AND status = 'ACTIVE'
                    RETURNING id, team_id, price
                )
                INSERT INTO purse_entry (id, tournament_id, team_id, kind, points, squad_member_id)
                SELECT :entry, :tid, team_id, 'REPLACEMENT_REFUND', price, id FROM withdrawn
                """).param("tid", tid).param("applicant", applicantId).param("entry", entryId).update();
    }

    public boolean existsActiveByNameAndPhone(UUID tid, String name, String phone) {
        return Boolean.TRUE.equals(jdbc.sql("""
                SELECT count(*) > 0 FROM applicant
                WHERE tournament_id = :tid AND lower(name) = lower(:name) AND phone = :phone
                  AND status IN ('SUBMITTED', 'PAYMENT_VERIFIED', 'APPROVED')""")
                .param("tid", tid).param("name", name).param("phone", phone)
                .query(Boolean.class).single());
    }

    public void setStatusToken(UUID tid, UUID id, UUID statusToken) {
        jdbc.sql("UPDATE applicant SET status_token = :st WHERE tournament_id = :tid AND id = :id")
                .param("st", statusToken).param("tid", tid).param("id", id).update();
    }

    public Optional<ApplicantRow> findByStatusToken(UUID tid, UUID statusToken) {
        return jdbc.sql("SELECT " + COLS + " FROM applicant WHERE tournament_id = :tid AND status_token = :st")
                .param("tid", tid).param("st", statusToken).query(ApplicantRepository::map).optional();
    }

    public Optional<ApplicantRow> find(UUID tid, UUID id) {
        return jdbc.sql("SELECT " + COLS + " FROM applicant WHERE tournament_id = :tid AND id = :id")
                .param("tid", tid).param("id", id).query(ApplicantRepository::map).optional();
    }

    /** Locks the row for the rest of the transaction, so two concurrent actions on the same applicant serialize. */
    public Optional<ApplicantRow> findForUpdate(UUID tid, UUID id) {
        return jdbc.sql("SELECT " + COLS + " FROM applicant WHERE tournament_id = :tid AND id = :id FOR UPDATE")
                .param("tid", tid).param("id", id).query(ApplicantRepository::map).optional();
    }

    public List<ApplicantRow> list(UUID tid, List<String> statuses) {
        String arr = statuses == null || statuses.isEmpty() ? null
                : statuses.stream().collect(java.util.stream.Collectors.joining(",", "{", "}"));
        return jdbc.sql("SELECT " + COLS + " FROM applicant WHERE tournament_id = :tid"
                        + " AND (CAST(:statuses AS text[]) IS NULL OR status = ANY(CAST(:statuses AS text[])))"
                        + " ORDER BY created_at")
                .param("tid", tid).param("statuses", arr)
                .query(ApplicantRepository::map).list();
    }

    /** Current approved counts by role, for the pool-feasibility check and the pool banner (BR-APP-04). */
    public PoolFeasibilityChecker.RoleCounts approvedCounts(UUID tid) {
        return jdbc.sql("""
                SELECT approved_role, count(*) AS n FROM applicant
                WHERE tournament_id = :tid AND status = 'APPROVED' GROUP BY approved_role""")
                .param("tid", tid).query((rs, n) -> new Object[] {rs.getString("approved_role"), rs.getInt("n")}).list()
                .stream().reduce(PoolFeasibilityChecker.RoleCounts.ZERO, (acc, row) -> switch ((String) row[0]) {
                    case "BATSMAN" -> new PoolFeasibilityChecker.RoleCounts(acc.batsman() + (int) row[1], acc.bowler(), acc.allRounder(), acc.fielder());
                    case "BOWLER" -> new PoolFeasibilityChecker.RoleCounts(acc.batsman(), acc.bowler() + (int) row[1], acc.allRounder(), acc.fielder());
                    case "ALL_ROUNDER" -> new PoolFeasibilityChecker.RoleCounts(acc.batsman(), acc.bowler(), acc.allRounder() + (int) row[1], acc.fielder());
                    default -> new PoolFeasibilityChecker.RoleCounts(acc.batsman(), acc.bowler(), acc.allRounder(), acc.fielder() + (int) row[1]);
                }, (a, b) -> a);
    }

    public boolean updateDetails(UUID tid, UUID id, String name, String phone, boolean declaredBatting,
                                 boolean declaredBowling, String jerseySize, int expectedVersion) {
        return jdbc.sql("""
                UPDATE applicant SET name = :name, phone = :phone, declared_batting = :bat, declared_bowling = :bowl,
                       jersey_size = :jersey, updated_at = now(), version = version + 1
                WHERE tournament_id = :tid AND id = :id AND version = :v""")
                .param("name", name).param("phone", phone).param("bat", declaredBatting).param("bowl", declaredBowling)
                .param("jersey", jerseySize).param("tid", tid).param("id", id).param("v", expectedVersion).update() == 1;
    }

    public void setCaptain(UUID tid, UUID id, boolean isCaptain) {
        jdbc.sql("UPDATE applicant SET is_captain = :cap, updated_at = now() WHERE tournament_id = :tid AND id = :id")
                .param("cap", isCaptain).param("tid", tid).param("id", id).update();
    }

    public void setPhoto(UUID tid, UUID id, UUID photoImageId) {
        jdbc.sql("UPDATE applicant SET photo_image_id = :img, updated_at = now(), version = version + 1"
                + " WHERE tournament_id = :tid AND id = :id")
                .param("img", photoImageId).param("tid", tid).param("id", id).update();
    }

    /** SUBMITTED -> PAYMENT_VERIFIED. Returns false if it was already past SUBMITTED (P-36: caller treats that as "already recorded"). */
    public boolean verifyPayment(UUID tid, UUID id, UUID verifiedBy) {
        return jdbc.sql("""
                UPDATE applicant SET status = 'PAYMENT_VERIFIED', payment_verified_at = now(), payment_verified_by = :by,
                       updated_at = now(), version = version + 1
                WHERE tournament_id = :tid AND id = :id AND status = 'SUBMITTED'""")
                .param("by", verifiedBy).param("tid", tid).param("id", id).update() == 1;
    }

    /** PAYMENT_VERIFIED -> APPROVED. */
    public void approve(UUID tid, UUID id, String role, UUID priceGroupId, UUID approvedBy) {
        jdbc.sql("""
                UPDATE applicant SET status = 'APPROVED', approved_role = :role, price_group_id = :grp,
                       approved_at = now(), approved_by = :by, updated_at = now(), version = version + 1
                WHERE tournament_id = :tid AND id = :id""")
                .param("role", role).param("grp", priceGroupId).param("by", approvedBy).param("tid", tid).param("id", id).update();
    }

    /** APPROVED only, and only before the auction starts (checked by the caller, BR-APP-08). */
    public boolean setPriceGroup(UUID tid, UUID id, UUID priceGroupId, int expectedVersion) {
        return jdbc.sql("""
                UPDATE applicant SET price_group_id = :grp, updated_at = now(), version = version + 1
                WHERE tournament_id = :tid AND id = :id AND version = :v""")
                .param("grp", priceGroupId).param("tid", tid).param("id", id).param("v", expectedVersion).update() == 1;
    }

    /** SUBMITTED -> REJECTED. Returns false if it was already closed (P-36). */
    public boolean reject(UUID tid, UUID id, UUID closedBy, String reason) {
        return close(tid, id, "REJECTED", closedBy, reason, "SUBMITTED");
    }

    /** PAYMENT_VERIFIED -> RELEASED. Returns false if it was already closed (P-36). */
    public boolean release(UUID tid, UUID id, UUID closedBy, String reason) {
        return close(tid, id, "RELEASED", closedBy, reason, "PAYMENT_VERIFIED");
    }

    /** APPROVED -> WITHDRAWN. Returns false if it was already closed (P-36). */
    public boolean withdraw(UUID tid, UUID id, UUID closedBy, String reason) {
        return close(tid, id, "WITHDRAWN", closedBy, reason, "APPROVED");
    }

    public boolean hasAuctionOrSquadLinks(UUID tid) {
        return Boolean.TRUE.equals(jdbc.sql("""
                SELECT EXISTS (SELECT 1 FROM auction_lot WHERE tournament_id = :tid)
                    OR EXISTS (SELECT 1 FROM squad_member WHERE tournament_id = :tid)""")
                .param("tid", tid).query(Boolean.class).single());
    }

    public boolean hasAuctionLinks(UUID tid) {
        return Boolean.TRUE.equals(jdbc.sql("""
                SELECT EXISTS (SELECT 1 FROM auction_lot WHERE tournament_id = :tid)""")
                .param("tid", tid).query(Boolean.class).single());
    }

    /** Deletes all applicants, pre-auction captain/draw rows, refunds, and applicant photos (only safe before auction starts). */
    public int deleteAllBeforeAuction(UUID tid) {
        List<UUID> photoIds = jdbc.sql("""
                SELECT photo_image_id FROM applicant
                WHERE tournament_id = :tid AND photo_image_id IS NOT NULL""")
                .param("tid", tid).query(UUID.class).list();
        jdbc.sql("DELETE FROM captain_draw_invite WHERE tournament_id = :tid").param("tid", tid).update();
        jdbc.sql("DELETE FROM captain_draw WHERE tournament_id = :tid").param("tid", tid).update();
        jdbc.sql("DELETE FROM purse_entry WHERE tournament_id = :tid").param("tid", tid).update();
        jdbc.sql("DELETE FROM topup_activation WHERE tournament_id = :tid").param("tid", tid).update();
        jdbc.sql("DELETE FROM squad_member WHERE tournament_id = :tid").param("tid", tid).update();
        jdbc.sql("DELETE FROM refund WHERE tournament_id = :tid").param("tid", tid).update();
        int removed = jdbc.sql("DELETE FROM applicant WHERE tournament_id = :tid").param("tid", tid).update();
        if (!photoIds.isEmpty()) {
            jdbc.sql("DELETE FROM image WHERE tournament_id = :tid AND kind = 'PHOTO' AND id IN (:ids)")
                    .param("tid", tid).param("ids", photoIds).update();
        }
        return removed;
    }

    private boolean close(UUID tid, UUID id, String newStatus, UUID closedBy, String reason, String fromStatus) {
        return jdbc.sql("""
                UPDATE applicant SET status = :s, closed_at = now(), closed_by = :by, closed_reason = :reason,
                       updated_at = now(), version = version + 1
                WHERE tournament_id = :tid AND id = :id AND status = :from""")
                .param("s", newStatus).param("by", closedBy).param("reason", reason)
                .param("tid", tid).param("id", id).param("from", fromStatus).update() == 1;
    }

    static ApplicantRow map(ResultSet rs, int n) throws SQLException {
        return new ApplicantRow((UUID) rs.getObject("id"), (UUID) rs.getObject("tournament_id"), rs.getString("name"),
                rs.getString("phone"), rs.getBoolean("declared_batting"), rs.getBoolean("declared_bowling"),
                rs.getString("submitted_by"), (UUID) rs.getObject("photo_image_id"), rs.getString("status"),
                ts(rs, "payment_verified_at"), (UUID) rs.getObject("payment_verified_by"), rs.getString("approved_role"),
                ts(rs, "approved_at"), (UUID) rs.getObject("approved_by"), (UUID) rs.getObject("price_group_id"),
                ts(rs, "closed_at"), (UUID) rs.getObject("closed_by"), rs.getString("closed_reason"),
                ts(rs, "created_at"), rs.getInt("version"), rs.getString("jersey_size"),
                rs.getBoolean("is_captain"));
    }

    private static Instant ts(ResultSet rs, String col) throws SQLException {
        Timestamp t = rs.getTimestamp(col);
        return t == null ? null : t.toInstant();
    }
}
