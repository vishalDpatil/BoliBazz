package com.bolibazz.identity;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Storage for one-time organizer setup/reset tokens and forgot-password requests. */
@Repository
public class PasswordActionRepository {

    public record TokenRow(UUID id, UUID userId, String tokenHash, String purpose, Instant expiresAt, Instant usedAt) {
    }

    public record ResetRequestRow(UUID id, UUID userId, String username, String displayName, String accountStatus,
                                  Instant createdAt) {
    }

    private final JdbcClient jdbc;

    public PasswordActionRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public void invalidateOpenTokens(UUID userId) {
        jdbc.sql("UPDATE password_action_token SET used_at = now() WHERE user_id = :u AND used_at IS NULL")
                .param("u", userId).update();
    }

    public void insertToken(UUID id, UUID userId, String tokenHash, String purpose, Instant expiresAt, UUID createdBy) {
        jdbc.sql("""
                INSERT INTO password_action_token (id, user_id, token_hash, purpose, expires_at, created_by)
                VALUES (:id, :u, :h, :p, :e, :c)
                """)
                .param("id", id)
                .param("u", userId)
                .param("h", tokenHash)
                .param("p", purpose)
                .param("e", java.sql.Timestamp.from(expiresAt))
                .param("c", createdBy)
                .update();
    }

    public Optional<TokenRow> findTokenByHash(String tokenHash) {
        return jdbc.sql("""
                SELECT id, user_id, token_hash, purpose, expires_at, used_at
                FROM password_action_token
                WHERE token_hash = :h
                """)
                .param("h", tokenHash)
                .query((rs, n) -> new TokenRow(
                        (UUID) rs.getObject("id"),
                        (UUID) rs.getObject("user_id"),
                        rs.getString("token_hash"),
                        rs.getString("purpose"),
                        UserRepository.instant(rs, "expires_at"),
                        UserRepository.instant(rs, "used_at")))
                .optional();
    }

    /** Atomically marks an unused, unexpired token as used; returns 0 if already used or expired. */
    public int markTokenUsed(UUID id, Instant now) {
        return jdbc.sql("""
                UPDATE password_action_token
                SET used_at = :now
                WHERE id = :id AND used_at IS NULL AND expires_at > :now
                """)
                .param("id", id).param("now", java.sql.Timestamp.from(now)).update();
    }

    public boolean hasPendingRequest(UUID userId) {
        return jdbc.sql("SELECT EXISTS (SELECT 1 FROM password_reset_request WHERE user_id = :u AND status = 'PENDING')")
                .param("u", userId).query(Boolean.class).single();
    }

    public int insertResetRequestIfNonePending(UUID id, UUID userId, String usernameSubmitted) {
        return jdbc.sql("""
                INSERT INTO password_reset_request (id, user_id, username_submitted, status)
                VALUES (:id, :u, :name, 'PENDING')
                ON CONFLICT (user_id) WHERE status = 'PENDING' DO NOTHING
                """)
                .param("id", id).param("u", userId).param("name", usernameSubmitted).update();
    }

    public List<ResetRequestRow> listPendingRequests() {
        return jdbc.sql("""
                SELECT r.id, r.user_id, u.username, u.display_name, u.status AS account_status, r.created_at
                FROM password_reset_request r
                JOIN app_user u ON u.id = r.user_id
                WHERE r.status = 'PENDING'
                ORDER BY r.created_at DESC
                """)
                .query((rs, n) -> new ResetRequestRow(
                        (UUID) rs.getObject("id"),
                        (UUID) rs.getObject("user_id"),
                        rs.getString("username"),
                        rs.getString("display_name"),
                        rs.getString("account_status"),
                        UserRepository.instant(rs, "created_at")))
                .list();
    }

    public Optional<ResetRequestRow> findPendingRequestById(UUID id) {
        return jdbc.sql("""
                SELECT r.id, r.user_id, u.username, u.display_name, u.status AS account_status, r.created_at
                FROM password_reset_request r
                JOIN app_user u ON u.id = r.user_id
                WHERE r.id = :id AND r.status = 'PENDING'
                """)
                .param("id", id)
                .query((rs, n) -> new ResetRequestRow(
                        (UUID) rs.getObject("id"),
                        (UUID) rs.getObject("user_id"),
                        rs.getString("username"),
                        rs.getString("display_name"),
                        rs.getString("account_status"),
                        UserRepository.instant(rs, "created_at")))
                .optional();
    }

    public void resolvePendingRequestsForUser(UUID userId, UUID adminId) {
        jdbc.sql("""
                UPDATE password_reset_request
                SET status = 'RESOLVED', resolved_at = now(), resolved_by = :a
                WHERE user_id = :u AND status = 'PENDING'
                """)
                .param("u", userId).param("a", adminId).update();
    }

    public int dismissRequest(UUID id, UUID adminId) {
        return jdbc.sql("""
                UPDATE password_reset_request
                SET status = 'DISMISSED', resolved_at = now(), resolved_by = :a
                WHERE id = :id AND status = 'PENDING'
                """)
                .param("id", id).param("a", adminId).update();
    }
}
