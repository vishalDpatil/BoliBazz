package com.bolibazz.tournament;

import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Idempotency keys for create requests: a retried or double-tapped "Create" returns the first result. */
@Repository
public class IdempotencyRepository {

    public record Entry(String requestHash, UUID tournamentId) {
    }

    private final JdbcClient jdbc;

    public IdempotencyRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * Claims the key. If another request holds the same key, PostgreSQL waits for it to finish, so two parallel
     * identical requests can never both create a tournament.
     */
    public boolean claim(UUID actorId, UUID key, String requestHash) {
        return jdbc.sql("""
                INSERT INTO idempotency_key (actor_id, key, request_hash) VALUES (:a, :k, :h)
                ON CONFLICT (actor_id, key) DO NOTHING""")
                .param("a", actorId).param("k", key).param("h", requestHash).update() == 1;
    }

    public Optional<Entry> find(UUID actorId, UUID key) {
        return jdbc.sql("SELECT request_hash, tournament_id FROM idempotency_key WHERE actor_id = :a AND key = :k")
                .param("a", actorId).param("k", key)
                .query((rs, n) -> new Entry(rs.getString("request_hash"), (UUID) rs.getObject("tournament_id")))
                .optional();
    }

    public void complete(UUID actorId, UUID key, UUID tournamentId, int status) {
        jdbc.sql("""
                UPDATE idempotency_key SET tournament_id = :t, response_status = :s,
                       response_body = jsonb_build_object('tournamentId', CAST(:t AS text))
                WHERE actor_id = :a AND key = :k""")
                .param("t", tournamentId).param("s", status).param("a", actorId).param("k", key).update();
    }
}
