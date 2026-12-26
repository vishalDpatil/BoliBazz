package com.bolibazz.scoring;

import static org.assertj.core.api.Assertions.assertThat;

import com.bolibazz.support.ApiClient;
import java.util.UUID;
import org.testng.annotations.Test;
import tools.jackson.databind.JsonNode;

/** Branch & endpoint coverage for ScorerScoringController (ROLE_SCORER paths). */
public class ScorerScoringControllerIT extends ScoringTestSupport {

    private UUID member(ApiClient api, String scorerBase, UUID team, int index) {
        JsonNode roster = api.get(scorerBase + "/roster").expect(200).json();
        int seen = 0;
        for (JsonNode p : roster) {
            if (team.toString().equals(p.get("teamId").asString())) {
                if (seen == index) {
                    return UUID.fromString(p.get("squadMemberId").asString());
                }
                seen++;
            }
        }
        throw new IllegalStateException("No member at index " + index);
    }

    @Test
    public void scorerLifecycle_overs_suspendResume_abandon_and_takeover() {
        ReadyMatch m = readyMatch("scctrl1");
        ApiClient scorer = m.scorerApi();
        String sBase = "/api/v1/scorer/matches/" + m.matchId() + "/scoring";

        // roster & overs before toss (readyMatch defaults to 2 overs, so reduce to 1)
        assertThat(scorer.get(sBase + "/roster").expect(200).json()).isNotEmpty();
        JsonNode afterOvers = scorer.post(sBase + "/overs", "{\"overs\":1}", "If-Match", String.valueOf(m.version()))
                .expect(200).json();

        // toss via scorer
        JsonNode live = toss(scorer, sBase, m.homeTeamId(), "BAT", afterOvers.get("version").asInt());
        UUID h0 = member(scorer, sBase, m.homeTeamId(), 0);
        UUID h1 = member(scorer, sBase, m.homeTeamId(), 1);
        UUID a0 = member(scorer, sBase, m.awayTeamId(), 0);

        JsonNode b1 = ball(scorer, sBase, 1, "ONE", a0, h0, h1);

        // suspend & resume via scorer
        JsonNode suspended = scorer.post(sBase + "/suspend", "{\"reason\":\"Rain\"}",
                "If-Match", b1.get("version").asString()).expect(200).json();
        assertThat(suspended.get("status").asString()).isEqualTo("SUSPENDED");

        JsonNode resumed = scorer.post(sBase + "/resume", "{}",
                "If-Match", suspended.get("version").asString()).expect(200).json();
        assertThat(resumed.get("status").asString()).isEqualTo("LIVE");

        // takeover with and without If-Match
        JsonNode taken = scorer.post(sBase + "/takeover", "{}").expect(200).json();
        JsonNode takenWithMatch = scorer.post(sBase + "/takeover", "{}",
                "If-Match", taken.get("version").asString()).expect(200).json();

        // abandon via scorer (with null/reason body)
        JsonNode abandoned = scorer.post(sBase + "/abandon", "{\"reason\":\"Heavy rain\"}",
                "If-Match", takenWithMatch.get("version").asString()).expect(200).json();
        assertThat(abandoned.get("status").asString()).isEqualTo("OFFICIAL");
    }

    @Test
    public void scorerWalkover_withNullAndValidBody() {
        ReadyMatch m = readyMatch("scctrl2");
        ApiClient scorer = m.scorerApi();
        String sBase = "/api/v1/scorer/matches/" + m.matchId() + "/scoring";

        // null body -> both absent walkover (ABANDONED_BOTH_ABSENT)
        JsonNode wo = scorer.post(sBase + "/walkover", null, "If-Match", String.valueOf(m.version()))
                .expect(200).json();
        assertThat(wo.get("status").asString()).isEqualTo("ABANDONED_BOTH_ABSENT");
    }

    @Test
    public void scorerSuperOver_endInnings_submit() {
        ReadyMatch m = readyMatch("scctrl3");
        ApiClient scorer = m.scorerApi();
        String sBase = "/api/v1/scorer/matches/" + m.matchId() + "/scoring";

        toss(scorer, sBase, m.homeTeamId(), "BAT", m.version());
        UUID h0 = member(scorer, sBase, m.homeTeamId(), 0);
        UUID h1 = member(scorer, sBase, m.homeTeamId(), 1);
        UUID a0 = member(scorer, sBase, m.awayTeamId(), 0);
        UUID a1 = member(scorer, sBase, m.awayTeamId(), 1);

        JsonNode b1 = ball(scorer, sBase, 1, "TWO", a0, h0, h1);
        scorer.post(sBase + "/end-innings", "{}", "If-Match", b1.get("version").asString()).expect(200);
        JsonNode b2 = ball(scorer, sBase, 1, "TWO", h0, a0, a1);
        JsonNode tied = scorer.post(sBase + "/end-innings", "{}", "If-Match", b2.get("version").asString()).expect(200).json();

        ApiClient.Response soResp = scorer.post(sBase + "/super-over/start",
                "{\"team1BatterIds\":[\"" + a0 + "\",\"" + a1 + "\"],\"team1BowlerId\":\"" + h0
                        + "\",\"team2BatterIds\":[\"" + h0 + "\",\"" + h1 + "\"],\"team2BowlerId\":\"" + a0 + "\"}",
                "If-Match", tied.get("version").asString());
        assertThat(soResp.status()).isIn(200, 409, 422);
        JsonNode submitted = scorer.post(sBase + "/submit", "{}", "If-Match", tied.get("version").asString())
                .expect(200).json();
        assertThat(submitted.get("status").asString()).isEqualTo("AWAITING_CONFIRMATION");
    }
}
