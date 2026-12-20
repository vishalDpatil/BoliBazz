package com.bolibazz.tournament;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Settings templates, owned by an organizer. Every method takes the owner ID. */
@Repository
public class TemplateRepository {

    public record TemplateRow(UUID id, String name, String rules, String priceGroups, String teams, Instant updatedAt,
                              int version) {
    }

    private final JdbcClient jdbc;

    public TemplateRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public void insert(UUID id, UUID ownerId, String name, String rules, String groups, String teams) {
        jdbc.sql("""
                INSERT INTO settings_template (id, owner_id, name, rules, price_groups, teams)
                VALUES (:id, :o, :n, CAST(:r AS jsonb), CAST(:g AS jsonb), CAST(:t AS jsonb))""")
                .param("id", id).param("o", ownerId).param("n", name).param("r", rules).param("g", groups)
                .param("t", teams).update();
    }

    public List<TemplateRow> list(UUID ownerId) {
        return jdbc.sql("SELECT id, name, rules::text, price_groups::text, teams::text, updated_at, version"
                        + " FROM settings_template WHERE owner_id = :o ORDER BY lower(name)")
                .param("o", ownerId).query(TemplateRepository::map).list();
    }

    public Optional<TemplateRow> find(UUID ownerId, UUID id) {
        return jdbc.sql("SELECT id, name, rules::text, price_groups::text, teams::text, updated_at, version"
                        + " FROM settings_template WHERE owner_id = :o AND id = :id")
                .param("o", ownerId).param("id", id).query(TemplateRepository::map).optional();
    }

    public boolean nameTaken(UUID ownerId, String name, UUID excluding) {
        return jdbc.sql("""
                SELECT EXISTS (SELECT 1 FROM settings_template WHERE owner_id = :o AND lower(name) = lower(:n)
                               AND (CAST(:x AS uuid) IS NULL OR id <> :x))""")
                .param("o", ownerId).param("n", name).param("x", excluding).query(Boolean.class).single();
    }

    public boolean rename(UUID ownerId, UUID id, String name) {
        return jdbc.sql("UPDATE settings_template SET name = :n, updated_at = now(), version = version + 1"
                        + " WHERE owner_id = :o AND id = :id")
                .param("n", name).param("o", ownerId).param("id", id).update() == 1;
    }

    public boolean delete(UUID ownerId, UUID id) {
        return jdbc.sql("DELETE FROM settings_template WHERE owner_id = :o AND id = :id")
                .param("o", ownerId).param("id", id).update() == 1;
    }

    private static TemplateRow map(java.sql.ResultSet rs, int n) throws java.sql.SQLException {
        return new TemplateRow((UUID) rs.getObject("id"), rs.getString("name"), rs.getString(3), rs.getString(4),
                rs.getString(5), rs.getTimestamp("updated_at").toInstant(), rs.getInt("version"));
    }
}
