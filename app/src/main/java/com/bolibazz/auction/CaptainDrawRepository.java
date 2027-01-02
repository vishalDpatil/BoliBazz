package com.bolibazz.auction;

import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import tools.jackson.databind.json.JsonMapper;

@Repository
class CaptainDrawRepository {
    private final JdbcClient jdbc;
    private final JsonMapper json;

    CaptainDrawRepository(JdbcClient jdbc, JsonMapper json) {
        this.jdbc = jdbc;
        this.json = json;
    }

    CaptainDraw latest(UUID tid) {
        return jdbc.sql("""
                SELECT snapshot FROM captain_draw WHERE tournament_id = :tid ORDER BY version DESC LIMIT 1
                """).param("tid", tid).query(String.class).optional()
                .map(s -> json.readValue(s, CaptainDraw.class)).orElseGet(() -> CaptainDraw.empty(0));
    }

    boolean recorded(UUID tid, UUID key) {
        return jdbc.sql("""
                SELECT EXISTS(SELECT 1 FROM captain_draw WHERE tournament_id = :tid AND request_key = :key)
                """).param("tid", tid).param("key", key).query(Boolean.class).single();
    }

    void append(UUID tid, UUID key, CaptainDraw draw) {
        jdbc.sql("""
                INSERT INTO captain_draw (tournament_id, version, request_key, active, snapshot)
                VALUES (:tid, :version, :key, :active, CAST(:snapshot AS jsonb))
                """).param("tid", tid).param("version", draw.version()).param("key", key)
                .param("active", draw.active()).param("snapshot", json.writeValueAsString(draw)).update();
    }
}
