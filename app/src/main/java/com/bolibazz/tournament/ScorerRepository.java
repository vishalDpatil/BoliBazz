package com.bolibazz.tournament;

import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** The single scorer login of a tournament (BR-ACC-03, C-39). */
@Repository
public class ScorerRepository {

    public record ScorerRow(UUID id, UUID tournamentId, String username, String passwordHash, boolean mustChangePassword,
                            String status, int credentialVersion) {
    }

    private static final String COLS = "id, tournament_id, username, password_hash, must_change_password, status,"
            + " credential_version";

    private final JdbcClient jdbc;

    public ScorerRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public Optional<ScorerRow> find(UUID tournamentId) {
        return jdbc.sql("SELECT " + COLS + " FROM scorer_login WHERE tournament_id = :tid")
                .param("tid", tournamentId).query(ScorerRepository::map).optional();
    }

    public Optional<ScorerRow> findById(UUID id) {
        return jdbc.sql("SELECT " + COLS + " FROM scorer_login WHERE id = :id").param("id", id)
                .query(ScorerRepository::map).optional();
    }

    public Optional<ScorerRow> findByUsername(String username) {
        return jdbc.sql("SELECT " + COLS + " FROM scorer_login WHERE lower(username) = lower(:u)")
                .param("u", username).query(ScorerRepository::map).optional();
    }

    public boolean usernameTaken(String username) {
        return jdbc.sql("SELECT EXISTS (SELECT 1 FROM scorer_login WHERE lower(username) = lower(:u))")
                .param("u", username).query(Boolean.class).single();
    }

    public void insert(UUID id, UUID tournamentId, String username, String hash) {
        jdbc.sql("INSERT INTO scorer_login (id, tournament_id, username, password_hash) VALUES (:id, :tid, :u, :h)")
                .param("id", id).param("tid", tournamentId).param("u", username).param("h", hash).update();
    }

    /** New password; bumps credential_version so the old session's next action is refused (AC-ACC-10). */
    public int setPassword(UUID id, String hash, boolean mustChange) {
        return jdbc.sql("""
                UPDATE scorer_login SET password_hash = :h, must_change_password = :m,
                       credential_version = credential_version + 1, version = version + 1
                WHERE id = :id RETURNING credential_version""")
                .param("h", hash).param("m", mustChange).param("id", id).query(Integer.class).single();
    }

    public void setStatus(UUID id, String status) {
        jdbc.sql("""
                UPDATE scorer_login SET status = :s, credential_version = credential_version + 1, version = version + 1
                WHERE id = :id""").param("s", status).param("id", id).update();
    }

    private static ScorerRow map(java.sql.ResultSet rs, int n) throws java.sql.SQLException {
        return new ScorerRow((UUID) rs.getObject("id"), (UUID) rs.getObject("tournament_id"), rs.getString("username"),
                rs.getString("password_hash"), rs.getBoolean("must_change_password"), rs.getString("status"),
                rs.getInt("credential_version"));
    }
}
