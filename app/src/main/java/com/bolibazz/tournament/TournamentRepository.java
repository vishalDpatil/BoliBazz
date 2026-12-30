package com.bolibazz.tournament;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * Tournament rows. Every read of an organizer's tournament takes the owner ID as well (BR-ACC-02):
 * there is deliberately no "find by ID alone" method.
 */
@Repository
public class TournamentRepository {

    private static final String COLS = """
            id, owner_id, name, status, viewer_code, viewer_code_version, registration_token, auction_started_at,
            first_toss_at, first_payment_verified_at, first_official_league_result_at, first_official_result_at,
            created_at, version""";

    private final JdbcClient jdbc;

    public TournamentRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public void insert(UUID id, UUID ownerId, String name, String viewerCode, String registrationToken, UUID copiedFrom) {
        jdbc.sql("""
                INSERT INTO tournament (id, owner_id, name, viewer_code, registration_token, copied_from_id)
                VALUES (:id, :owner, :name, :code, :token, :from)""")
                .param("id", id).param("owner", ownerId).param("name", name)
                .param("code", viewerCode).param("token", registrationToken).param("from", copiedFrom).update();
    }

    public Optional<TournamentRow> findOwned(UUID id, UUID ownerId) {
        return jdbc.sql("SELECT " + COLS + " FROM tournament WHERE id = :id AND owner_id = :owner")
                .param("id", id).param("owner", ownerId).query(TournamentRepository::map).optional();
    }

    /** Platform admin read-only lookup (callers must check {@code user.platformAdmin()}). */
    public Optional<TournamentRow> findById(UUID id) {
        return jdbc.sql("SELECT " + COLS + " FROM tournament WHERE id = :id")
                .param("id", id).query(TournamentRepository::map).optional();
    }

    /** Same as findOwned, but locks the row for the rest of the transaction (serializes edits). */
    public Optional<TournamentRow> findOwnedForUpdate(UUID id, UUID ownerId) {
        return jdbc.sql("SELECT " + COLS + " FROM tournament WHERE id = :id AND owner_id = :owner FOR UPDATE")
                .param("id", id).param("owner", ownerId).query(TournamentRepository::map).optional();
    }

    public List<TournamentRow> listByOwner(UUID ownerId, String status) {
        return jdbc.sql("SELECT " + COLS + " FROM tournament WHERE owner_id = :owner AND (CAST(:status AS text) IS NULL OR status = :status)"
                        + " ORDER BY created_at DESC")
                .param("owner", ownerId).param("status", status).query(TournamentRepository::map).list();
    }

    /** Public lookup for viewers: the code is the only key. */
    public Optional<TournamentRow> findByViewerCode(String code) {
        return jdbc.sql("SELECT " + COLS + " FROM tournament WHERE viewer_code = :code")
                .param("code", code).query(TournamentRepository::map).optional();
    }

    /** Public lookup for the registration form: the token is the only key (module 2). */
    public Optional<TournamentRow> findByRegistrationToken(String token) {
        return jdbc.sql("SELECT " + COLS + " FROM tournament WHERE registration_token = :t")
                .param("t", token).query(TournamentRepository::map).optional();
    }

    public Optional<String> findName(UUID id) {
        return jdbc.sql("SELECT name FROM tournament WHERE id = :id").param("id", id).query(String.class).optional();
    }

    public boolean nameTaken(UUID ownerId, String name, UUID excludingId) {
        return jdbc.sql("""
                SELECT EXISTS (SELECT 1 FROM tournament
                               WHERE owner_id = :owner AND lower(name) = lower(:name)
                                 AND (CAST(:excluding AS uuid) IS NULL OR id <> :excluding))""")
                .param("owner", ownerId).param("name", name).param("excluding", excludingId)
                .query(Boolean.class).single();
    }

    public boolean viewerCodeExists(String code) {
        return jdbc.sql("SELECT EXISTS (SELECT 1 FROM tournament WHERE viewer_code = :c)")
                .param("c", code).query(Boolean.class).single();
    }

    public boolean registrationTokenExists(String token) {
        return jdbc.sql("SELECT EXISTS (SELECT 1 FROM tournament WHERE registration_token = :t)")
                .param("t", token).query(Boolean.class).single();
    }

    public void updateViewerCode(UUID id, UUID ownerId, String code) {
        jdbc.sql("""
                UPDATE tournament SET viewer_code = :code, viewer_code_version = viewer_code_version + 1,
                       updated_at = now(), version = version + 1
                WHERE id = :id AND owner_id = :owner""")
                .param("code", code).param("id", id).param("owner", ownerId).update();
    }

    public void rename(UUID id, UUID ownerId, String name) {
        jdbc.sql("UPDATE tournament SET name = :name, updated_at = now(), version = version + 1 WHERE id = :id AND owner_id = :owner")
                .param("name", name).param("id", id).param("owner", ownerId).update();
    }

    /** Module 2, C-62: set once, on the very first verified payment; later calls are no-ops. */
    public void markFirstPaymentVerified(UUID id) {
        jdbc.sql("""
                UPDATE tournament SET first_payment_verified_at = now(), version = version + 1
                WHERE id = :id AND first_payment_verified_at IS NULL""").param("id", id).update();
    }

    /** Module 3, C-38: set once, when the auction starts; locks the auction-settings fields (LockPolicy). */
    public void markAuctionStarted(UUID id) {
        jdbc.sql("""
                UPDATE tournament SET auction_started_at = now(), version = version + 1
                WHERE id = :id AND auction_started_at IS NULL""").param("id", id).update();
    }

    /** Clears auction_started_at when an organizer stops and resets the auction before matches start. */
    public void clearAuctionStarted(UUID id) {
        jdbc.sql("""
                UPDATE tournament SET auction_started_at = NULL, updated_at = now(), version = version + 1
                WHERE id = :id""").param("id", id).update();
    }

    /** Module 5/6, C-10/C-12/P-19: set once when the first Official league or overall result is confirmed. */
    public void markFirstOfficialLeagueResult(UUID id) {
        jdbc.sql("""
                UPDATE tournament SET first_official_league_result_at = now(), version = version + 1
                WHERE id = :id AND first_official_league_result_at IS NULL""").param("id", id).update();
    }

    public void markFirstOfficialResult(UUID id) {
        jdbc.sql("""
                UPDATE tournament SET first_official_result_at = now(), version = version + 1
                WHERE id = :id AND first_official_result_at IS NULL""").param("id", id).update();
    }

    public void setStatus(UUID id, UUID ownerId, String status) {
        jdbc.sql("UPDATE tournament SET status = :s, updated_at = now(), version = version + 1 WHERE id = :id AND owner_id = :owner")
                .param("s", status).param("id", id).param("owner", ownerId).update();
    }

    /** Cascades to rules, teams, images, price groups and the scorer login. */
    public void delete(UUID id) {
        jdbc.sql("DELETE FROM tournament WHERE id = :id").param("id", id).update();
    }

    /** Platform admin only: names, owners and stage, no private data (C-64). */
    public List<TournamentRow> listAll(UUID ownerId) {
        return jdbc.sql("SELECT " + COLS + " FROM tournament WHERE (CAST(:owner AS uuid) IS NULL OR owner_id = :owner)"
                        + " ORDER BY created_at DESC")
                .param("owner", ownerId).query(TournamentRepository::map).list();
    }

    /** Platform admin only. */
    public Optional<TournamentRow> findAny(UUID id) {
        return jdbc.sql("SELECT " + COLS + " FROM tournament WHERE id = :id")
                .param("id", id).query(TournamentRepository::map).optional();
    }

    public Optional<TournamentRow> findAnyForUpdate(UUID id) {
        return jdbc.sql("SELECT " + COLS + " FROM tournament WHERE id = :id FOR UPDATE")
                .param("id", id).query(TournamentRepository::map).optional();
    }

    static TournamentRow map(ResultSet rs, int n) throws SQLException {
        return new TournamentRow((UUID) rs.getObject("id"), (UUID) rs.getObject("owner_id"), rs.getString("name"),
                rs.getString("status"), rs.getString("viewer_code"), rs.getInt("viewer_code_version"),
                rs.getString("registration_token"), ts(rs, "auction_started_at"), ts(rs, "first_toss_at"),
                ts(rs, "first_payment_verified_at"), ts(rs, "first_official_league_result_at"),
                ts(rs, "first_official_result_at"), ts(rs, "created_at"), rs.getInt("version"));
    }

    private static Instant ts(ResultSet rs, String col) throws SQLException {
        Timestamp t = rs.getTimestamp(col);
        return t == null ? null : t.toInstant();
    }
}
