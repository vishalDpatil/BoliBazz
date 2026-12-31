package com.bolibazz.tournament;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Team rows. Every method takes the tournament ID (BR-ACC-02). */
@Repository
public class TeamRepository {

    public record TeamRow(UUID id, UUID tournamentId, int position, String name, String shortCode, int version,
                          UUID logoImageId, String logoSha, String ownerName, UUID ownerPhotoImageId,
                          String ownerPhotoSha) {

        public TeamRow(UUID id, UUID tournamentId, int position, String name, String shortCode, int version,
                       UUID logoImageId, String logoSha) {
            this(id, tournamentId, position, name, shortCode, version, logoImageId, logoSha, null, null, null);
        }

        /** True while the team still has its automatic name, e.g. "Team 5" (W-04). */
        public boolean hasDefaultName() {
            return name.equals("Team " + position);
        }
    }

    private final JdbcClient jdbc;

    public TeamRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public List<TeamRow> list(UUID tournamentId) {
        return jdbc.sql("""
                        SELECT t.id, t.tournament_id, t.position, t.name, t.short_code, t.version,
                               t.logo_image_id, i.sha256,
                               t.owner_name, t.owner_photo_image_id, oi.sha256 AS owner_photo_sha256
                        FROM team t
                        LEFT JOIN image i ON i.id = t.logo_image_id AND i.tournament_id = t.tournament_id
                        LEFT JOIN image oi ON oi.id = t.owner_photo_image_id AND oi.tournament_id = t.tournament_id
                        WHERE t.tournament_id = :tid ORDER BY t.position""")
                .param("tid", tournamentId)
                .query((rs, n) -> new TeamRow((UUID) rs.getObject("id"), (UUID) rs.getObject("tournament_id"),
                        rs.getInt("position"), rs.getString("name"), rs.getString("short_code"), rs.getInt("version"),
                        (UUID) rs.getObject("logo_image_id"), rs.getString("sha256"),
                        rs.getString("owner_name"), (UUID) rs.getObject("owner_photo_image_id"),
                        rs.getString("owner_photo_sha256")))
                .list();
    }

    public Optional<TeamRow> find(UUID tournamentId, UUID teamId) {
        return list(tournamentId).stream().filter(t -> t.id().equals(teamId)).findFirst();
    }

    public void insert(UUID id, UUID tournamentId, int position, String name, String shortCode) {
        insert(id, tournamentId, position, name, shortCode, null);
    }

    public void insert(UUID id, UUID tournamentId, int position, String name, String shortCode, UUID logoImageId) {
        jdbc.sql("""
                INSERT INTO team (id, tournament_id, position, name, short_code, logo_image_id)
                VALUES (:id, :tid, :p, :n, :c, :logo)""")
                .param("id", id).param("tid", tournamentId).param("p", position).param("n", name).param("c", shortCode)
                .param("logo", logoImageId).update();
    }

    /** Removes the highest-numbered teams and their logos/owner photos (C-60). */
    public void deleteAbove(UUID tournamentId, int position) {
        record RemovedImages(UUID logo, UUID ownerPhoto) {}
        List<RemovedImages> removed = jdbc.sql(
                        "DELETE FROM team WHERE tournament_id = :tid AND position > :p RETURNING logo_image_id, owner_photo_image_id")
                .param("tid", tournamentId).param("p", position)
                .query((rs, n) -> new RemovedImages((UUID) rs.getObject(1), (UUID) rs.getObject(2))).list();
        for (RemovedImages imgs : removed) {
            if (imgs.logo() != null) {
                jdbc.sql("DELETE FROM image WHERE tournament_id = :tid AND id = :id")
                        .param("tid", tournamentId).param("id", imgs.logo()).update();
            }
            if (imgs.ownerPhoto() != null) {
                jdbc.sql("DELETE FROM image WHERE tournament_id = :tid AND id = :id")
                        .param("tid", tournamentId).param("id", imgs.ownerPhoto()).update();
            }
        }
    }

    public void setLogo(UUID tournamentId, UUID teamId, UUID imageId) {
        jdbc.sql("UPDATE team SET logo_image_id = :img, version = version + 1 WHERE tournament_id = :tid AND id = :id")
                .param("img", imageId).param("tid", tournamentId).param("id", teamId).update();
    }

    public void setOwnerPhoto(UUID tournamentId, UUID teamId, UUID imageId) {
        jdbc.sql("UPDATE team SET owner_photo_image_id = :img, version = version + 1 WHERE tournament_id = :tid AND id = :id")
                .param("img", imageId).param("tid", tournamentId).param("id", teamId).update();
    }

    public boolean rename(UUID tournamentId, UUID teamId, String name, String shortCode, int expectedVersion) {
        return jdbc.sql("""
                UPDATE team SET name = :n, short_code = :c, version = version + 1
                WHERE tournament_id = :tid AND id = :id AND version = :v""")
                .param("n", name).param("c", shortCode).param("tid", tournamentId).param("id", teamId)
                .param("v", expectedVersion).update() == 1;
    }

    public boolean update(UUID tournamentId, UUID teamId, String name, String shortCode, String ownerName,
                          int expectedVersion) {
        return jdbc.sql("""
                UPDATE team SET name = :n, short_code = :c, owner_name = :o, version = version + 1
                WHERE tournament_id = :tid AND id = :id AND version = :v""")
                .param("n", name).param("c", shortCode).param("o", ownerName).param("tid", tournamentId)
                .param("id", teamId).param("v", expectedVersion).update() == 1;
    }
}
