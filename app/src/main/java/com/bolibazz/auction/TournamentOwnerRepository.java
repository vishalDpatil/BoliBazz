package com.bolibazz.auction;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Standalone tournament owners (registered before Chitthi draw). Every query takes tournamentId (BR-ACC-02). */
@Repository
public class TournamentOwnerRepository {

    public record OwnerRow(UUID id, UUID tournamentId, String name, UUID photoImageId, String photoSha, Instant createdAt) {
    }

    private final JdbcClient jdbc;

    public TournamentOwnerRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public List<OwnerRow> list(UUID tournamentId) {
        return jdbc.sql("""
                SELECT o.id, o.tournament_id, o.name, o.photo_image_id, i.sha256, o.created_at
                FROM tournament_owner o
                LEFT JOIN image i ON i.id = o.photo_image_id AND i.tournament_id = o.tournament_id
                WHERE o.tournament_id = :tid
                ORDER BY o.created_at, lower(o.name)""")
                .param("tid", tournamentId)
                .query((rs, n) -> new OwnerRow(
                        (UUID) rs.getObject("id"),
                        (UUID) rs.getObject("tournament_id"),
                        rs.getString("name"),
                        (UUID) rs.getObject("photo_image_id"),
                        rs.getString("sha256"),
                        rs.getTimestamp("created_at").toInstant()))
                .list();
    }

    public Optional<OwnerRow> find(UUID tournamentId, UUID ownerId) {
        return jdbc.sql("""
                SELECT o.id, o.tournament_id, o.name, o.photo_image_id, i.sha256, o.created_at
                FROM tournament_owner o
                LEFT JOIN image i ON i.id = o.photo_image_id AND i.tournament_id = o.tournament_id
                WHERE o.tournament_id = :tid AND o.id = :id""")
                .param("tid", tournamentId).param("id", ownerId)
                .query((rs, n) -> new OwnerRow(
                        (UUID) rs.getObject("id"),
                        (UUID) rs.getObject("tournament_id"),
                        rs.getString("name"),
                        (UUID) rs.getObject("photo_image_id"),
                        rs.getString("sha256"),
                        rs.getTimestamp("created_at").toInstant()))
                .optional();
    }

    public boolean existsByName(UUID tournamentId, String name, UUID excludeId) {
        return Boolean.TRUE.equals(jdbc.sql("""
                SELECT EXISTS (
                    SELECT 1 FROM tournament_owner
                    WHERE tournament_id = :tid AND lower(name) = lower(:name)
                      AND (CAST(:exclude AS uuid) IS NULL OR id <> :exclude)
                )""")
                .param("tid", tournamentId).param("name", name).param("exclude", excludeId)
                .query(Boolean.class).single());
    }

    public void insert(UUID id, UUID tournamentId, String name, UUID photoImageId) {
        jdbc.sql("""
                INSERT INTO tournament_owner (id, tournament_id, name, photo_image_id)
                VALUES (:id, :tid, :name, :photo)""")
                .param("id", id).param("tid", tournamentId).param("name", name).param("photo", photoImageId)
                .update();
    }

    public void setPhoto(UUID tournamentId, UUID ownerId, UUID imageId) {
        jdbc.sql("UPDATE tournament_owner SET photo_image_id = :img WHERE tournament_id = :tid AND id = :id")
                .param("img", imageId).param("tid", tournamentId).param("id", ownerId)
                .update();
    }

    public void delete(UUID tournamentId, UUID ownerId) {
        jdbc.sql("DELETE FROM tournament_owner WHERE tournament_id = :tid AND id = :id")
                .param("tid", tournamentId).param("id", ownerId)
                .update();
    }
}
