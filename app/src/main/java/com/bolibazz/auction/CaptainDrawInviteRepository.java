package com.bolibazz.auction;

import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class CaptainDrawInviteRepository {
    private final JdbcClient jdbc;

    CaptainDrawInviteRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    UUID issue(UUID tid, int version, UUID key) {
        jdbc.sql("""
                INSERT INTO captain_draw_invite (tournament_id, draw_version, request_key, token)
                VALUES (:tid, :version, :key, :token)
                ON CONFLICT (tournament_id, request_key) DO NOTHING
                """).param("tid", tid).param("version", version).param("key", key)
                .param("token", UUID.randomUUID()).update();
        return jdbc.sql("""
                SELECT token FROM captain_draw_invite
                WHERE tournament_id = :tid AND request_key = :key AND draw_version = :version
                  AND used_at IS NULL AND expires_at > now()
                """).param("tid", tid).param("key", key).param("version", version)
                .query(UUID.class).optional().orElseThrow(CaptainDrawService::inviteUnavailable);
    }

    Optional<Integer> activeVersion(UUID tid, UUID token) {
        return jdbc.sql("""
                SELECT draw_version FROM captain_draw_invite
                WHERE tournament_id = :tid AND token = :token AND used_at IS NULL AND expires_at > now()
                """).param("tid", tid).param("token", token).query(Integer.class).optional();
    }

    boolean consume(UUID tid, UUID token, int version) {
        return jdbc.sql("""
                UPDATE captain_draw_invite SET used_at = now()
                WHERE tournament_id = :tid AND token = :token AND draw_version = :version
                  AND used_at IS NULL AND expires_at > now()
                """).param("tid", tid).param("token", token).param("version", version).update() == 1;
    }
}
