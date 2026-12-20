package com.bolibazz.fixtures;

import com.bolibazz.support.ApiClient;
import com.bolibazz.support.IntegrationTestNg;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

/**
 * A tournament with teams and a finished auction, ready to generate fixtures (LLD §B.7: tests don't need the
 * full auction flow - squad members are seeded directly via SQL, the same pattern as module 3's withdrawal tests).
 */
public abstract class FixtureTestSupport extends IntegrationTestNg {

    protected record MiniFixtures(Organizer organizer, UUID tid, List<UUID> teamIds) {
    }

    /** teamCount teams, a finished auction, playingSide active squad members seeded per team. */
    protected MiniFixtures setup(String prefix, String format, int teamCount, String roundRobin,
                                 String playoffFormat, int playingSide, int squadSizePerTeam) {
        Organizer org = newOrganizer(prefix);
        UUID tid = createTournament(org.api(), prefix + " Cup");
        setRules(org.api(), tid, format, teamCount, roundRobin, playoffFormat, playingSide);
        List<UUID> teamIds = teamIdsOf(org.api(), tid);
        seedFinishedAuction(tid);
        for (UUID teamId : teamIds) {
            for (int i = 0; i < squadSizePerTeam; i++) {
                UUID applicantId = seedApprovedApplicant(tid, prefix + "-" + teamId.toString().substring(0, 4) + "-" + i, "BATSMAN");
                seedSquadMember(tid, teamId, applicantId, "BATSMAN", 100);
            }
        }
        return new MiniFixtures(org, tid, teamIds);
    }

    protected void setRules(ApiClient api, UUID tid, String format, int teamCount, String roundRobin,
                            String playoffFormat, int playingSide) {
        JsonNode view = api.get("/api/v1/tournaments/" + tid + "/rules").json();
        ObjectNode rules = (ObjectNode) JsonMapper.builder().build().readTree(view.get("rules").toString());
        rules.put("format", format);
        rules.put("teamCount", teamCount);
        rules.put("squadSize", Math.max(playingSide, 2));
        rules.put("playingSide", playingSide);
        rules.put("oversPerSide", playingSide); // fresh-bowler-every-over: needs exactly playingSide bowlers
        rules.put("batMin", 0);
        rules.put("batMax", Math.max(playingSide, 2));
        rules.put("bowlMin", 0);
        rules.put("bowlMax", Math.max(playingSide, 2));
        rules.put("arMin", 0);
        rules.put("arMax", Math.max(playingSide, 2));
        rules.put("purse", 2000);
        rules.put("basePrice", 100);
        rules.put("minIncrement", 10);
        rules.put("roundRobin", roundRobin);
        rules.put("playoffFormat", playoffFormat);
        api.put("/api/v1/tournaments/" + tid + "/rules", rules.toString(), "If-Match", view.get("version").asString()).expect(200);
    }

    protected List<UUID> teamIdsOf(ApiClient api, UUID tid) {
        List<UUID> out = new ArrayList<>();
        api.get("/api/v1/tournaments/" + tid + "/teams").json().forEach(t -> out.add(UUID.fromString(t.get("id").asString())));
        return out;
    }

    protected void seedFinishedAuction(UUID tid) {
        jdbc.sql("INSERT INTO auction (tournament_id, status, round) VALUES (:tid, 'FINISHED', 1)").param("tid", tid).update();
    }

    protected UUID seedApprovedApplicant(UUID tid, String name, String role) {
        UUID id = UUID.randomUUID();
        jdbc.sql("""
                INSERT INTO applicant (id, tournament_id, name, phone, declared_batting, declared_bowling,
                    submitted_by, status, payment_verified_at, approved_role, approved_at)
                VALUES (:id, :tid, :name, '9000000000', true, true, 'SELF', 'APPROVED', now(), :role, now())""")
                .param("id", id).param("tid", tid).param("name", name).param("role", role).update();
        return id;
    }

    protected UUID seedSquadMember(UUID tid, UUID teamId, UUID applicantId, String role, int price) {
        UUID id = UUID.randomUUID();
        jdbc.sql("""
                INSERT INTO squad_member (id, tournament_id, team_id, applicant_id, role, price, acquired_via, round)
                VALUES (:id, :tid, :team, :applicant, :role, :price, 'BID', 1)""")
                .param("id", id).param("tid", tid).param("team", teamId).param("applicant", applicantId)
                .param("role", role).param("price", price).update();
        return id;
    }

    protected JsonNode regenerate(ApiClient api, UUID tid) {
        return api.post("/api/v1/tournaments/" + tid + "/fixtures/regenerate", null).expect(200).json();
    }

    protected JsonNode listFixtures(ApiClient api, UUID tid) {
        return api.get("/api/v1/tournaments/" + tid + "/fixtures").expect(200).json();
    }

    protected JsonNode matchByStage(JsonNode matches, String stage, int index) {
        List<JsonNode> found = new ArrayList<>();
        matches.forEach(m -> {
            if (m.get("stage").asString().equals(stage)) {
                found.add(m);
            }
        });
        return found.get(index);
    }
}
