package com.bolibazz.scoring;

import static org.assertj.core.api.Assertions.assertThat;

import com.bolibazz.support.ApiClient;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.testng.annotations.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

/** AC-COR-04/05/09/11, AC-FIX-05, AC-INT-04, AC-SET-05: submit/return/confirm, corrections on Official results, locks. */
public class CorrectionAcceptanceIT extends ScoringTestSupport {

    @Test
    public void AC_COR_04_submittedScorecard_awaitsConfirmation_standingsUnchanged() {
        ReadyMatch m = readyMatch("cor04");
        String code = viewerCode(m.organizer().api(), m.tid());
        String base = playToSubmit(m);

        assertThat(statusMessage(code, m)).isEqualTo("Awaiting organizer confirmation");
        assertThat(viewerStandings(code)).isEmpty();

        confirm(m.organizer().api(), base);
        assertThat(viewerStandings(code)).hasSize(2);
    }

    @Test
    public void AC_COR_09_returnedScorecard_showsReturned_standingsUnchanged_scorerCanCorrectAndResubmit() {
        ReadyMatch m = readyMatch("cor09");
        ApiClient api = m.organizer().api();
        String code = viewerCode(api, m.tid());
        String base = playToSubmit(m);

        api.post(base + "/return", "{\"reason\":\"Check ball 1\"}", "If-Match", version(api, base)).expect(200);
        assertThat(statusMessage(code, m)).isEqualTo("Returned for correction");
        assertThat(viewerStandings(code)).isEmpty();

        String scorerBase = "/api/v1/scorer/matches/" + m.matchId() + "/scoring";
        UUID ball1 = UUID.fromString(api.get(base + "/deliveries").expect(200).json().get(0).get("id").asString());
        UUID corr = UUID.fromString(m.scorerApi().post(scorerBase + "/corrections",
                "{\"deliveryId\":\"" + ball1 + "\",\"proposedChange\":{\"control\":\"TWO\"},\"reason\":\"Was a four\"}",
                "Idempotency-Key", UUID.randomUUID().toString()).expect(200).json().get("id").asString());
        api.post(base + "/corrections/" + corr + "/decide", "{\"approve\":true,\"approveVoid\":null}").expect(200);

        m.scorerApi().post(scorerBase + "/submit", "{}", "If-Match", version(api, base)).expect(200);
        assertThat(statusMessage(code, m)).isEqualTo("Awaiting organizer confirmation");
    }

    @Test
    public void AC_COR_11_officialResult_scorerCorrectionChangesNothingUntilApproved() {
        ReadyMatch m = readyMatch("cor11");
        ApiClient api = m.organizer().api();
        String code = viewerCode(api, m.tid());
        String base = playToSubmit(m);
        confirm(api, base);
        UUID home = m.homeTeamId();
        UUID away = m.awayTeamId();
        assertThat(rowOf(viewerStandings(code), home).get("won").asInt()).isEqualTo(1);

        // Innings 2's only ball (a dot) is corrected to a four: the chasing team would now win.
        UUID inn2Ball = UUID.fromString(api.get(base + "/deliveries").expect(200).json().get(1).get("id").asString());
        UUID corr = UUID.fromString(m.scorerApi().post("/api/v1/scorer/matches/" + m.matchId() + "/scoring/corrections",
                "{\"deliveryId\":\"" + inn2Ball + "\",\"proposedChange\":{\"control\":\"TWO\"},\"reason\":\"Was a four\"}",
                "Idempotency-Key", UUID.randomUUID().toString()).expect(200).json().get("id").asString());

        assertThat(statusMessage(code, m)).isEqualTo("Under correction");
        assertThat(rowOf(viewerStandings(code), home).get("won").asInt()).isEqualTo(1);
        assertThat(rowOf(viewerStandings(code), away).get("won").asInt()).isZero();

        api.post(base + "/corrections/" + corr + "/decide", "{\"approve\":true,\"approveVoid\":null}").expect(200);
        assertThat(rowOf(viewerStandings(code), away).get("won").asInt()).isEqualTo(1);
        assertThat(rowOf(viewerStandings(code), home).get("won").asInt()).isZero();
    }

    @Test
    public void AC_COR_07_reopenedOfficialLeagueResultKeepsPublicStandingsUntilApproval() {
        ReadyMatch match = readyMatch("cor07");
        ApiClient api = match.organizer().api();
        String code = viewerCode(api, match.tid());
        String base = playToSubmit(match);
        confirm(api, base);
        JsonNode officialTable = viewerStandings(code);
        assertThat(rowOf(officialTable, match.homeTeamId()).get("won").asInt()).isEqualTo(1);

        api.post(base + "/reopen", "{\"reason\":\"Check a chase delivery\"}", "If-Match", version(api, base)).expect(200);

        assertThat(statusMessage(code, match)).isEqualTo("Under correction");
        assertThat(viewerStandings(code)).isEqualTo(officialTable);

        String deliveryId = api.get(base + "/deliveries").expect(200).json().get(1).get("id").asString();
        String proposal = """
                {"deliveryId":"%s","proposedChange":{"control":"TWO"},"reason":"Missed two runs"}
                """.formatted(deliveryId);
        String correctionId = api.post(base + "/corrections", proposal,
                "Idempotency-Key", UUID.randomUUID().toString()).expect(200).json().get("id").asString();
        assertThat(viewerStandings(code)).isEqualTo(officialTable);

        api.post(base + "/corrections/" + correctionId + "/decide", "{\"approve\":true}").expect(200);
        assertThat(rowOf(viewerStandings(code), match.awayTeamId()).get("won").asInt()).isEqualTo(1);
        assertThat(rowOf(viewerStandings(code), match.homeTeamId()).get("won").asInt()).isZero();
    }

    @Test
    public void AC_COR_05_correctionAfterPlayoffFill_tableAndNrrUpdate() {
        MiniFixtures m = setup("cor05", "LEAGUE_PLAYOFFS", 3, "SINGLE", "TOP2", 2, 2);
        ApiClient api = m.organizer().api();
        regenerate(api, m.tid());
        String code = viewerCode(api, m.tid());
        List<JsonNode> league = new ArrayList<>();
        listFixtures(api, m.tid()).forEach(f -> {
            if ("LEAGUE".equals(f.get("stage").asString())) {
                league.add(f);
            }
        });
        String[][] runs = {{"TWO", "DOT"}, {"ONE", "DOT"}, {"TWO", "DOT"}};
        UUID secondMatch = null;
        for (int i = 0; i < 3; i++) {
            playLeagueMatch(api, m.tid(), league.get(i), runs[i][0], runs[i][1], true);
        }
        secondMatch = UUID.fromString(league.get(1).get("id").asString());
        JsonNode finalBefore = playoff(api, m.tid(), "Final");
        assertThat(finalBefore.get("homeTeam").isNull()).isFalse();
        String tableBefore = viewerStandings(code).toString();

        String base = "/api/v1/tournaments/" + m.tid() + "/matches/" + secondMatch + "/scoring";
        UUID inn1Ball = UUID.fromString(api.get(base + "/deliveries").expect(200).json().get(0).get("id").asString());
        UUID corr = UUID.fromString(api.post(base + "/corrections",
                "{\"deliveryId\":\"" + inn1Ball + "\",\"proposedChange\":{\"control\":\"TWO\"},\"reason\":\"Missed run\"}",
                "Idempotency-Key", UUID.randomUUID().toString()).expect(200).json().get("id").asString());
        api.post(base + "/corrections/" + corr + "/decide", "{\"approve\":true,\"approveVoid\":null}").expect(200);

        assertThat(viewerStandings(code).toString()).isNotEqualTo(tableBefore);
        JsonNode finalAfter = playoff(api, m.tid(), "Final");
        assertThat(finalAfter.get("homeTeam").isNull()).isFalse();
        assertThat(finalAfter.get("awayTeam").isNull()).isFalse();
    }

    @Test
    public void AC_FIX_05_oneLeagueResultAwaitingConfirmation_playoffFixturesNotFilled() {
        MiniFixtures m = setup("fix05", "LEAGUE_PLAYOFFS", 3, "SINGLE", "TOP2", 2, 2);
        ApiClient api = m.organizer().api();
        regenerate(api, m.tid());
        List<JsonNode> league = new ArrayList<>();
        listFixtures(api, m.tid()).forEach(f -> {
            if ("LEAGUE".equals(f.get("stage").asString())) {
                league.add(f);
            }
        });
        playLeagueMatch(api, m.tid(), league.get(0), "TWO", "DOT", true);
        playLeagueMatch(api, m.tid(), league.get(1), "ONE", "DOT", true);
        playLeagueMatch(api, m.tid(), league.get(2), "TWO", "DOT", false); // submitted, not confirmed

        JsonNode fin = playoff(api, m.tid(), "Final");
        assertThat(fin.get("homeTeam").isNull()).isTrue();
        assertThat(fin.get("awayTeam").isNull()).isTrue();
        assertThat(fin.get("homePlaceholder").asString()).isEqualTo("1st place");
        assertThat(fin.get("awayPlaceholder").asString()).isEqualTo("2nd place");
        assertThat(fin.get("pendingReason").asString()).isEqualTo("Waiting for a league result");
    }

    @Test
    public void AC_INT_04_abandonedSemiFinal_isRecordedOfficialAbandoned() {
        MiniFixtures m = setup("int04", "KNOCKOUT", 4, "SINGLE", "TOP4", 2, 2);
        ApiClient api = m.organizer().api();
        regenerate(api, m.tid());
        JsonNode sf = matchByStage(listFixtures(api, m.tid()), "KNOCKOUT", 0);
        UUID id = UUID.fromString(sf.get("id").asString());

        JsonNode view = api.post("/api/v1/tournaments/" + m.tid() + "/matches/" + id + "/scoring/abandon",
                "{\"reason\":\"Rain\"}", "If-Match", String.valueOf(sf.get("version").asInt())).expect(200).json();
        assertThat(view.get("status").asString()).isEqualTo("OFFICIAL");
        JsonNode fin = matchByStage(listFixtures(api, m.tid()), "KNOCKOUT", 2);
        String expectedWinner = sf.get("homeTeam").get("teamId").asString();
        assertThat(fin.get("homeTeam").get("teamId").asString()).isEqualTo(expectedWinner);
    }

    @Test
    public void AC_SET_05_pointsAndTieBreakers_editableUntilFirstLeagueResultOfficial_thenBlockedWithReason() {
        MiniFixtures m = setup("set05", "LEAGUE", 3, "SINGLE", "TOP4", 2, 2);
        ApiClient api = m.organizer().api();
        String rulesPath = "/api/v1/tournaments/" + m.tid() + "/rules";
        saveRules(api, rulesPath, 3, false).expect(200);

        regenerate(api, m.tid());
        playLeagueMatch(api, m.tid(), listFixtures(api, m.tid()).get(0), "TWO", "DOT", true);

        ApiClient.Response points = saveRules(api, rulesPath, 4, false);
        assertThat(points.status()).isEqualTo(422);
        assertThat(points.code()).isEqualTo("FIELD_LOCKED");
        assertThat(points.body()).contains("the first league result became Official");
        ApiClient.Response order = saveRules(api, rulesPath, 3, true);
        assertThat(order.status()).isEqualTo(422);
        assertThat(order.code()).isEqualTo("FIELD_LOCKED");
    }

    // ---------------------------------------------------------------- helpers

    private ApiClient.Response saveRules(ApiClient api, String path, int pointsWin, boolean reverseTieBreakers) {
        JsonNode view = api.get(path).expect(200).json();
        ObjectNode rules = (ObjectNode) JsonMapper.builder().build().readTree(view.get("rules").toString());
        rules.put("pointsWin", pointsWin);
        if (reverseTieBreakers) {
            // Points stay first and the draw last (V-rules); swap the two criteria after Points.
            ArrayNode tb = (ArrayNode) rules.get("tieBreakers");
            JsonNode second = tb.get(1);
            tb.set(1, tb.get(2));
            tb.set(2, second);
        }
        return api.put(path, rules.toString(), "If-Match", view.get("version").asString());
    }

    /** Toss, one ball each innings (home bats, home wins 1-0), scorer submits. Returns the organizer scoring base path. */
    private String playToSubmit(ReadyMatch m) {
        ApiClient api = m.organizer().api();
        String base = "/api/v1/tournaments/" + m.tid() + "/matches/" + m.matchId() + "/scoring";
        toss(api, base, m.homeTeamId(), "BAT", m.version());
        List<UUID> home = roster(api, base, m.homeTeamId());
        List<UUID> away = roster(api, base, m.awayTeamId());
        ball(api, base, 1, "ONE", away.get(0), home.get(0), home.get(1));
        api.post(base + "/end-innings", "{}", "If-Match", version(api, base)).expect(200);
        ball(api, base, 1, "DOT", home.get(0), away.get(0), away.get(1));
        m.scorerApi().post("/api/v1/scorer/matches/" + m.matchId() + "/scoring/submit", "{}",
                "If-Match", version(api, base)).expect(200);
        return base;
    }

    /** Lineups, toss (home bats), one ball per innings, submit; confirm unless {@code confirm} is false. */
    private void playLeagueMatch(ApiClient api, UUID tid, JsonNode f, String c1, String c2, boolean confirm) {
        UUID matchId = UUID.fromString(f.get("id").asString());
        UUID home = UUID.fromString(f.get("homeTeam").get("teamId").asString());
        UUID away = UUID.fromString(f.get("awayTeam").get("teamId").asString());
        int v = lineup(api, tid, matchId, home, f.get("version").asInt());
        v = lineup(api, tid, matchId, away, v);
        String base = "/api/v1/tournaments/" + tid + "/matches/" + matchId + "/scoring";
        toss(api, base, home, "BAT", v);
        List<UUID> h = roster(api, base, home);
        List<UUID> a = roster(api, base, away);
        ball(api, base, 1, c1, a.get(0), h.get(0), h.get(1));
        api.post(base + "/end-innings", "{}", "If-Match", version(api, base)).expect(200);
        ball(api, base, 1, c2, h.get(0), a.get(0), a.get(1));
        api.post(base + "/submit", "{}", "If-Match", version(api, base)).expect(200);
        if (confirm) {
            confirm(api, base);
        }
    }

    private void confirm(ApiClient api, String base) {
        api.post(base + "/confirm", "{}", "If-Match", version(api, base)).expect(200);
    }

    private String version(ApiClient api, String base) {
        return String.valueOf(api.get(base).expect(200).json().get("version").asInt());
    }

    private String statusMessage(String code, ReadyMatch m) {
        return anonymous().get("/api/v1/viewer/" + code + "/matches/" + m.matchId() + "/scoring").expect(200).json()
                .get("statusMessage").asString();
    }

    private JsonNode viewerStandings(String code) {
        return anonymous().get("/api/v1/viewer/" + code + "/standings").expect(200).json();
    }

    private JsonNode rowOf(JsonNode standings, UUID teamId) {
        for (JsonNode r : standings) {
            if (teamId.toString().equals(r.get("teamId").asString())) {
                return r;
            }
        }
        throw new AssertionError("Team not in standings: " + teamId);
    }

    private JsonNode playoff(ApiClient api, UUID tid, String slot) {
        for (JsonNode f : listFixtures(api, tid)) {
            if ("PLAYOFF".equals(f.get("stage").asString()) && slot.equals(f.get("slotLabel").asString())) {
                return f;
            }
        }
        throw new AssertionError("Playoff slot not found: " + slot);
    }

    private int lineup(ApiClient api, UUID tid, UUID matchId, UUID teamId, int version) {
        JsonNode eligible = api.get("/api/v1/tournaments/" + tid + "/fixtures/" + matchId + "/lineups/" + teamId
                + "/eligible-players").expect(200).json();
        List<String> ids = new ArrayList<>();
        eligible.forEach(p -> ids.add(p.get("squadMemberId").asString()));
        return api.post("/api/v1/tournaments/" + tid + "/fixtures/" + matchId + "/lineups/" + teamId,
                "{\"squadMemberIds\":[\"" + String.join("\",\"", ids) + "\"]}", "If-Match", String.valueOf(version))
                .expect(200).json().get("match").get("version").asInt();
    }

    private List<UUID> roster(ApiClient api, String base, UUID teamId) {
        List<UUID> out = new ArrayList<>();
        for (JsonNode p : api.get(base + "/roster").expect(200).json()) {
            if (teamId.toString().equals(p.get("teamId").asString())) {
                out.add(UUID.fromString(p.get("squadMemberId").asString()));
            }
        }
        return out;
    }
}
