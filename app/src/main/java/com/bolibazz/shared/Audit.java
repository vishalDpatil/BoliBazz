package com.bolibazz.shared;

import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/** Append-only audit trail. Runs inside the caller's transaction, so a failed change leaves no record. */
@Component
public class Audit {

    public enum Actor { ADMIN, ORGANIZER, SCORER, SYSTEM }

    private final JdbcClient jdbc;
    private final JsonMapper json;

    public Audit(JdbcClient jdbc, JsonMapper json) {
        this.jdbc = jdbc;
        this.json = json;
    }

    public void record(UUID tournamentId, Actor actorType, UUID actorId, String action, String entity,
                       UUID entityId, Object before, Object after) {
        jdbc.sql("""
                INSERT INTO audit_log (id, tournament_id, actor_type, actor_id, action, entity, entity_id, before, after)
                VALUES (:id, :tid, :actorType, :actorId, :action, :entity, :entityId,
                        CAST(:before AS jsonb), CAST(:after AS jsonb))
                """)
                .param("id", Ids.newId())
                .param("tid", tournamentId)
                .param("actorType", actorType.name())
                .param("actorId", actorId)
                .param("action", action)
                .param("entity", entity)
                .param("entityId", entityId)
                .param("before", before == null ? null : json.writeValueAsString(before))
                .param("after", after == null ? null : json.writeValueAsString(after))
                .update();
    }
}
