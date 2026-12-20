package com.bolibazz.identity;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class UserRepository {

    private static final String COLS = """
            id, username, display_name, phone, password_hash, is_platform_admin, must_change_password, status,
            credential_version, last_sign_in_at""";

    private final JdbcClient jdbc;

    public UserRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public Optional<UserAccount> findByUsername(String username) {
        return jdbc.sql("SELECT " + COLS + " FROM app_user WHERE lower(username) = lower(:u)")
                .param("u", username).query(UserRepository::map).optional();
    }

    public Optional<UserAccount> findById(UUID id) {
        return jdbc.sql("SELECT " + COLS + " FROM app_user WHERE id = :id")
                .param("id", id).query(UserRepository::map).optional();
    }

    public boolean anyPlatformAdmin() {
        return jdbc.sql("SELECT EXISTS (SELECT 1 FROM app_user WHERE is_platform_admin)").query(Boolean.class).single();
    }

    public void insert(UUID id, String username, String displayName, String phone, String hash, boolean admin) {
        jdbc.sql("""
                INSERT INTO app_user (id, username, display_name, phone, password_hash, is_platform_admin, must_change_password)
                VALUES (:id, :u, :d, :p, :h, :a, true)
                """)
                .param("id", id).param("u", username).param("d", displayName).param("p", phone)
                .param("h", hash).param("a", admin).update();
    }

    public void recordSignIn(UUID id) {
        jdbc.sql("UPDATE app_user SET last_sign_in_at = now(), updated_at = now() WHERE id = :id").param("id", id).update();
    }

    /** Sets a new password and bumps credential_version, which ends every other session of this account. */
    public int changePassword(UUID id, String hash, boolean mustChange) {
        return jdbc.sql("""
                UPDATE app_user SET password_hash = :h, must_change_password = :m,
                       credential_version = credential_version + 1, updated_at = now(), version = version + 1
                WHERE id = :id RETURNING credential_version""")
                .param("h", hash).param("m", mustChange).param("id", id).query(Integer.class).single();
    }

    /** Disabling bumps credential_version, which ends the account's open sessions at once. */
    public void setStatus(UUID id, String status) {
        jdbc.sql("""
                UPDATE app_user SET status = :s, credential_version = credential_version + 1, updated_at = now(),
                       version = version + 1
                WHERE id = :id""").param("s", status).param("id", id).update();
    }

    public List<OrganizerRow> listOrganizers() {
        return jdbc.sql("""
                SELECT u.id, u.username, u.display_name, u.status, u.is_platform_admin, u.last_sign_in_at,
                       (SELECT count(*) FROM tournament t WHERE t.owner_id = u.id) AS tournaments
                FROM app_user u ORDER BY lower(u.username)""")
                .query((rs, n) -> new OrganizerRow((UUID) rs.getObject("id"), rs.getString("username"),
                        rs.getString("display_name"), rs.getString("status"), rs.getBoolean("is_platform_admin"),
                        instant(rs, "last_sign_in_at"), rs.getInt("tournaments")))
                .list();
    }

    public java.util.Map<UUID, String> usernamesById() {
        java.util.Map<UUID, String> owners = new java.util.LinkedHashMap<>();
        jdbc.sql("SELECT id, username FROM app_user")
                .query((rs, n) -> owners.put((UUID) rs.getObject(1), rs.getString(2)))
                .list();
        return owners;
    }

    public record OrganizerRow(UUID id, String username, String displayName, String status, boolean platformAdmin,
                               Instant lastSignInAt, int tournaments) {
    }

    static UserAccount map(ResultSet rs, int n) throws SQLException {
        return new UserAccount((UUID) rs.getObject("id"), rs.getString("username"), rs.getString("display_name"),
                rs.getString("phone"), rs.getString("password_hash"), rs.getBoolean("is_platform_admin"),
                rs.getBoolean("must_change_password"), rs.getString("status"), rs.getInt("credential_version"),
                instant(rs, "last_sign_in_at"));
    }

    static Instant instant(ResultSet rs, String col) throws SQLException {
        Timestamp ts = rs.getTimestamp(col);
        return ts == null ? null : ts.toInstant();
    }
}
