package com.bolibazz.scoring;

import com.bolibazz.fixtures.FixtureTestSupport;
import com.bolibazz.support.ApiClient;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

/**
 * A tournament with a lineups-locked match, ready to score (LLD §B.7). Reuses module 4's {@link FixtureTestSupport}
 * for teams/squad/lineup setup, then adds a scorer login so scorer-side ITs don't repeat that wiring.
 */
public abstract class ScoringTestSupport extends FixtureTestSupport {

    protected record ReadyMatch(Organizer organizer, ApiClient scorerApi, UUID tid, UUID matchId, UUID homeTeamId,
                                UUID awayTeamId, int version) {
    }

    /** Teams, a finished auction, locked lineups and an active scorer session, ready for {@code POST .../toss}. */
    protected ReadyMatch readyMatch(String prefix) {
        return readyMatch(prefix, false);
    }

    protected ReadyMatch readySoloMatch(String prefix) {
        return readyMatch(prefix, true);
    }

    private ReadyMatch readyMatch(String prefix, boolean pairsOnly) {
        MiniFixtures m = setup(prefix, "LEAGUE", 3, "SINGLE", "TOP4", 2, 2);
        ApiClient api = m.organizer().api();
        if (pairsOnly) {
            JsonNode view = api.get("/api/v1/tournaments/" + m.tid() + "/rules").expect(200).json();
            ObjectNode rules = (ObjectNode) JsonMapper.builder().build().readTree(view.get("rules").toString());
            rules.put("lastBatterPlaysAlone", true);
            rules.put("soloRunCounting", "PAIRS_ONLY");
            api.put("/api/v1/tournaments/" + m.tid() + "/rules", rules.toString(), "If-Match",
                    view.get("version").asString()).expect(200);
        }
        regenerate(api, m.tid());
        JsonNode match = listFixtures(api, m.tid()).get(0);
        UUID matchId = UUID.fromString(match.get("id").asString());
        UUID home = UUID.fromString(match.get("homeTeam").get("teamId").asString());
        UUID away = UUID.fromString(match.get("awayTeam").get("teamId").asString());

        JsonNode afterHome = submitFullLineup(api, m.tid(), matchId, home, match.get("version").asInt());
        JsonNode afterAway = submitFullLineup(api, m.tid(), matchId, away, afterHome.get("match").get("version").asInt());
        int version = afterAway.get("match").get("version").asInt();

        ApiClient.Response created = api.post("/api/v1/tournaments/" + m.tid() + "/access/scorer",
                "{\"username\":\"sc-" + UUID.randomUUID().toString().substring(0, 8) + "\"}").expect(201);
        String username = created.json().get("username").asString();
        String temp = created.json().get("temporaryPassword").asString();
        ApiClient scorerApi = anonymous();
        scorerApi.post("/api/v1/auth/scorer/login", "{\"username\":\"" + username + "\",\"password\":\"" + temp + "\"}").expect(200);
        scorerApi.post("/api/v1/auth/change-password",
                "{\"currentPassword\":\"" + temp + "\",\"newPassword\":\"pw-" + UUID.randomUUID() + "\"}").expect(204);

        return new ReadyMatch(m.organizer(), scorerApi, m.tid(), matchId, home, away, version);
    }

    /** Records the toss (organizer path) and returns the resulting {@code MatchScoringView}. */
    protected JsonNode toss(ApiClient api, String base, UUID winnerTeamId, String decision, int version) {
        return api.post(base + "/toss", "{\"wonByTeamId\":\"" + winnerTeamId + "\",\"decision\":\"" + decision + "\"}",
                "If-Match", String.valueOf(version)).expect(200).json();
    }

    /** Submits one ball with the given control, no runs/dismissal, against the organizer or scorer base path. */
    protected JsonNode ball(ApiClient api, String base, int ballNumber, String control, UUID bowler, UUID striker, UUID nonStriker) {
        return api.post(base + "/balls", "{\"ballNumber\":" + ballNumber + ",\"control\":\"" + control + "\","
                        + "\"bowlerSquadMemberId\":\"" + bowler + "\",\"strikerSquadMemberId\":\"" + striker + "\","
                        + "\"nonStrikerSquadMemberId\":\"" + nonStriker + "\"}",
                "Idempotency-Key", UUID.randomUUID().toString()).expect(200).json();
    }

    protected JsonNode submitFullLineup(ApiClient api, UUID tid, UUID matchId, UUID teamId, int version) {
        List<String> ids = eligibleIds(api, tid, matchId, teamId);
        return api.post("/api/v1/tournaments/" + tid + "/fixtures/" + matchId + "/lineups/" + teamId,
                "{\"squadMemberIds\":[\"" + String.join("\",\"", ids) + "\"]}", "If-Match", String.valueOf(version))
                .expect(200).json();
    }

    private List<String> eligibleIds(ApiClient api, UUID tid, UUID matchId, UUID teamId) {
        JsonNode eligible = api.get("/api/v1/tournaments/" + tid + "/fixtures/" + matchId + "/lineups/" + teamId + "/eligible-players")
                .expect(200).json();
        List<String> ids = new ArrayList<>();
        eligible.forEach(p -> ids.add(p.get("squadMemberId").asString()));
        return ids;
    }
}
