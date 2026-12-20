package com.bolibazz.tournament;

import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Images stored in PostgreSQL (C-56). Every method takes the tournament ID (BR-ACC-02). */
@Repository
public class ImageRepository {

    public record Image(UUID id, String mime, int width, int height, String sha256, byte[] content) {
    }

    private final JdbcClient jdbc;

    public ImageRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public void insert(UUID id, UUID tournamentId, String kind, Image img) {
        jdbc.sql("""
                INSERT INTO image (id, tournament_id, kind, content, mime, width, height, sha256)
                VALUES (:id, :tid, :kind, :content, :mime, :w, :h, :sha)""")
                .param("id", id).param("tid", tournamentId).param("kind", kind).param("content", img.content())
                .param("mime", img.mime()).param("w", img.width()).param("h", img.height()).param("sha", img.sha256())
                .update();
    }

    public Optional<Image> find(UUID tournamentId, UUID id) {
        return jdbc.sql("SELECT id, mime, width, height, sha256, content FROM image WHERE tournament_id = :tid AND id = :id")
                .param("tid", tournamentId).param("id", id)
                .query((rs, n) -> new Image((UUID) rs.getObject("id"), rs.getString("mime"), rs.getInt("width"),
                        rs.getInt("height"), rs.getString("sha256"), rs.getBytes("content")))
                .optional();
    }

    public void delete(UUID tournamentId, UUID id) {
        jdbc.sql("DELETE FROM image WHERE tournament_id = :tid AND id = :id").param("tid", tournamentId).param("id", id).update();
    }
}
