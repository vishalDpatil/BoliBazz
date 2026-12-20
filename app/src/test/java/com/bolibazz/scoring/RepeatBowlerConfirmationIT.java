package com.bolibazz.scoring;

import static org.assertj.core.api.Assertions.assertThat;

import com.bolibazz.fixtures.FixtureTestSupport;
import com.bolibazz.support.ApiClient;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.testng.annotations.Test;
import tools.jackson.databind.JsonNode;

/** AC-MAT-03a / BR-MAT-05a / BR-WDR-07 / C-69: live repeat-bowler confirmation gate and decline-to-walkover. */
public class RepeatBowlerConfirmationIT extends FixtureTestSupport {

    private record ShortMatch(ApiClient api, UUID tid, UUID matchId, UUID home, UUID away, int version,
                              List<UUID> homePlayers, List<UUID> awayPlayers) {
    }

    private ShortMatch setupShortHandedMatch(String prefix) {
        MiniFixtures m = setup(prefix, "LEAGUE", 3, "SINGLE", "TOP4", 3, 3);
        ApiClient api = m.organizer().api();
        regenerate(api, m.tid());
        JsonNode match = listFixtures(api, m.tid()).get(0);
        UUID matchId = UUID.fromString(match.get("id").asString());
        UUID home = UUID.fromString(match.get("homeTeam").get("teamId").asString());
        UUID away = UUID.fromString(match.get("awayTeam").get("teamId").asString());

        // Withdraw 1 player from away's 3-player squad -> 2 players left for 3 overs (triggers C-69 repeat bowler).
        JsonNode awayEligibleBefore = api.get("/api/v1/tournaments/" + m.tid() + "/fixtures/" + matchId
                + "/lineups/" + away + "/eligible-players").expect(200).json();
        String withdrawnMemberId = awayEligibleBefore.get(2).get("squadMemberId").asString();
        api.post("/api/v1/tournaments/" + m.tid() + "/squads/members/" + withdrawnMemberId + "/withdraw",
                "{\"reason\":\"Injured\"}").expect(200);

        List<UUID> homePlayers = eligibleIds(api, m.tid(), matchId, home);
        List<UUID> awayPlayers = eligibleIds(api, m.tid(), matchId, away);
        assertThat(awayPlayers).hasSize(2);

        JsonNode afterHome = submitLineup(api, m.tid(), matchId, home, homePlayers, match.get("version").asInt());
        JsonNode afterAway = submitLineup(api, m.tid(), matchId, away, awayPlayers, afterHome.get("match").get("version").asInt());
        return new ShortMatch(api, m.tid(), matchId, home, away, afterAway.get("match").get("version").asInt(),
                homePlayers, awayPlayers);
    }

    @Test
    public void AC_MAT_03a_lastOverOfShortHandedTeam_blockedUntilConfirmed_thenAllowed() {
        ShortMatch m = setupShortHandedMatch("rbc1");
        String base = "/api/v1/tournaments/" + m.tid() + "/matches/" + m.matchId() + "/scoring";
        m.api().post(base + "/toss", "{\"wonByTeamId\":\"" + m.home() + "\",\"decision\":\"BAT\"}",
                "If-Match", String.valueOf(m.version())).expect(200);

        UUID h0 = m.homePlayers().get(0);
        UUID h1 = m.homePlayers().get(1);
        UUID a0 = m.awayPlayers().get(0);
        UUID a1 = m.awayPlayers().get(1);

        // Overs 1 and 2 (balls 1..12) don't need repeat-bowler confirmation yet.
        JsonNode latest = null;
        for (int b = 1; b <= 12; b++) {
            UUID bowler = b <= 6 ? a0 : a1;
            latest = m.api().post(base + "/balls", ballBody(b, "DOT", bowler, h0, h1),
                    "Idempotency-Key", UUID.randomUUID().toString()).expect(200).json();
        }
        assertThat(latest.get("repeatBowlerConfirmationNeeded").asBoolean()).isTrue();

        // Over 3 (repeat over) is blocked until confirmed.
        ApiClient.Response blocked = m.api().post(base + "/balls", ballBody(13, "DOT", a0, h0, h1),
                "Idempotency-Key", UUID.randomUUID().toString());
        assertThat(blocked.status()).isEqualTo(422);
        assertThat(blocked.code()).isEqualTo("REPEAT_BOWLER_CONFIRMATION_REQUIRED");

        JsonNode confirmed = m.api().post(base + "/repeat-bowler-confirmation",
                "{\"overNumber\":3,\"confirmed\":true}",
                "If-Match", String.valueOf(latest.get("version").asInt())).expect(200).json();
        assertThat(confirmed.get("repeatBowlerConfirmationNeeded").asBoolean()).isFalse();

        m.api().post(base + "/balls", ballBody(13, "ONE", a0, h0, h1),
                "Idempotency-Key", UUID.randomUUID().toString()).expect(200);
    }

    @Test
    public void AC_MAT_03a_decliningRepeatBowler_recordsWalkoverForBattingSide() {
        ShortMatch m = setupShortHandedMatch("rbc2");
        String base = "/api/v1/tournaments/" + m.tid() + "/matches/" + m.matchId() + "/scoring";
        JsonNode afterToss = m.api().post(base + "/toss", "{\"wonByTeamId\":\"" + m.home() + "\",\"decision\":\"BAT\"}",
                "If-Match", String.valueOf(m.version())).expect(200).json();

        JsonNode walkedOver = m.api().post(base + "/repeat-bowler-confirmation",
                "{\"overNumber\":3,\"confirmed\":false}",
                "If-Match", String.valueOf(afterToss.get("version").asInt())).expect(200).json();
        assertThat(walkedOver.get("status").asString()).isEqualTo("WALKOVER");

        JsonNode standings = m.api().get("/api/v1/tournaments/" + m.tid() + "/standings").expect(200).json();
        assertThat(standings.get(0).get("teamId").asString()).isEqualTo(m.home().toString());
        assertThat(standings.get(0).get("points").asInt()).isEqualTo(2);
    }

    private List<UUID> eligibleIds(ApiClient api, UUID tid, UUID matchId, UUID teamId) {
        JsonNode eligible = api.get("/api/v1/tournaments/" + tid + "/fixtures/" + matchId + "/lineups/" + teamId + "/eligible-players")
                .expect(200).json();
        List<UUID> out = new ArrayList<>();
        eligible.forEach(p -> out.add(UUID.fromString(p.get("squadMemberId").asString())));
        return out;
    }

    private JsonNode submitLineup(ApiClient api, UUID tid, UUID matchId, UUID teamId, List<UUID> ids, int version) {
        String quoted = ids.stream().map(UUID::toString).collect(java.util.stream.Collectors.joining("\",\""));
        return api.post("/api/v1/tournaments/" + tid + "/fixtures/" + matchId + "/lineups/" + teamId,
                "{\"squadMemberIds\":[\"" + quoted + "\"]}", "If-Match", String.valueOf(version)).expect(200).json();
    }

    private static String ballBody(int ballNumber, String control, UUID bowler, UUID striker, UUID nonStriker) {
        return "{\"ballNumber\":" + ballNumber + ",\"control\":\"" + control + "\","
                + "\"bowlerSquadMemberId\":\"" + bowler + "\",\"strikerSquadMemberId\":\"" + striker + "\","
                + "\"nonStrikerSquadMemberId\":\"" + nonStriker + "\"}";
    }
}
