package com.bolibazz.auction;

import static org.assertj.core.api.Assertions.assertThat;

import com.bolibazz.support.ApiClient;
import java.util.UUID;
import org.testng.annotations.Test;
import tools.jackson.databind.JsonNode;

/**
 * AC_WDR_02/03/08 (P-38: TestNG, module 3). Post-auction state is seeded directly via SQL (the same
 * pattern {@code ApprovalIT.seedApproved} uses), so each test only has to set up the one scenario it checks.
 */
public class PostAuctionWithdrawalIT extends AuctionTestSupport {

    @Test
    public void AC_WDR_02_withdrawalIsBlockedBeforeTheAuctionFinishes() {
        MiniAuction m = setupMiniAuction("wdr02");
        ApiClient api = m.organizer().api();
        start(api, m.tid()); // auction RUNNING, not FINISHED
        UUID memberId = seedSquadMember(m.tid(), m.teamIds().get(0), m.applicantIds().get(0), "BATSMAN", 100);

        ApiClient.Response r = api.post("/api/v1/tournaments/" + m.tid() + "/squads/members/" + memberId + "/withdraw", "{}");
        assertThat(r.status()).isEqualTo(422);
        assertThat(r.code()).isEqualTo("WITHDRAW_BEFORE_AUCTION_END");
    }

    @Test
    public void AC_WDR_03_replacementCandidatesShowAllowedAndBlockedRoles() {
        Organizer org = newOrganizer("wdr03");
        UUID tid = createTournament(org.api(), "WDR-03 Cup");
        ApiClient api = org.api();
        setRoleLimits(api, tid, 2, 3, 0, 1, 0, 2, 0, 1); // teamCount 2, squadSize 3, bat 0-1, bowl 0-2, ar 0-1
        var teamIds = teamIdsOf(api, tid);
        UUID team0 = teamIds.get(0);

        UUID arjun = seedApprovedApplicant(tid, "Arjun", "BATSMAN", true, false);
        UUID binod = seedApprovedApplicant(tid, "Binod", "BOWLER", false, true);
        UUID chetan = seedApprovedApplicant(tid, "Chetan", "BOWLER", false, true);
        seedFinishedAuction(tid);
        UUID arjunMember = seedSquadMember(tid, team0, arjun, "BATSMAN", 100);
        seedSquadMember(tid, team0, binod, "BOWLER", 100);
        seedSquadMember(tid, team0, chetan, "BOWLER", 100);
        UUID kiran = seedPaidApplicant(tid, "Kiran", true, true);

        api.post("/api/v1/tournaments/" + tid + "/squads/members/" + arjunMember + "/withdraw", "{}").expect(200);

        JsonNode candidates = api.get("/api/v1/tournaments/" + tid + "/squads/members/" + arjunMember + "/replacement-candidates")
                .expect(200).json();
        JsonNode kiranCandidate = findByApplicantId(candidates, kiran);
        java.util.List<String> allowed = new java.util.ArrayList<>();
        kiranCandidate.get("allowedRoles").forEach(r -> allowed.add(r.asString()));
        java.util.List<String> blocked = new java.util.ArrayList<>();
        kiranCandidate.get("blockedRoles").forEach(r -> blocked.add(r.get("role").asString()));
        assertThat(allowed).contains("BATSMAN", "ALL_ROUNDER");
        assertThat(blocked).contains("BOWLER"); // team0 already has 2 Bowlers (the max)
    }

    @Test
    public void AC_WDR_08_poolCapOnlyCountsActiveApprovedSoTheWithdrawnPlayerDoesNotBlockTheReplacement() {
        Organizer org = newOrganizer("wdr08");
        UUID tid = createTournament(org.api(), "WDR-08 Cup");
        ApiClient api = org.api();
        setRoleLimits(api, tid, 2, 3, 0, 1, 0, 2, 0, 1); // pool = 6
        var teamIds = teamIdsOf(api, tid);
        UUID team0 = teamIds.get(0);
        UUID team1 = teamIds.get(1);

        UUID arjun = seedApprovedApplicant(tid, "Arjun", "BATSMAN", true, false);
        UUID binod = seedApprovedApplicant(tid, "Binod", "BOWLER", false, true);
        UUID chetan = seedApprovedApplicant(tid, "Chetan", "BOWLER", false, true);
        seedApprovedApplicant(tid, "Deepak", "BOWLER", false, true);
        seedApprovedApplicant(tid, "Esha", "BOWLER", false, true);
        seedApprovedApplicant(tid, "Farah", "BOWLER", false, true);
        // Pool is exactly full (6 of 6) before the withdrawal.
        seedFinishedAuction(tid);
        UUID arjunMember = seedSquadMember(tid, team0, arjun, "BATSMAN", 100);
        seedSquadMember(tid, team0, binod, "BOWLER", 100);
        seedSquadMember(tid, team0, chetan, "BOWLER", 100);
        UUID kiran = seedPaidApplicant(tid, "Kiran", true, true);

        api.post("/api/v1/tournaments/" + tid + "/squads/members/" + arjunMember + "/withdraw", "{}").expect(200);

        ApiClient.Response r = api.post("/api/v1/tournaments/" + tid + "/squads/members/" + arjunMember + "/replace",
                "{\"applicantId\":\"" + kiran + "\",\"role\":\"ALL_ROUNDER\"}", "Idempotency-Key", UUID.randomUUID().toString());
        assertThat(r.status()).isEqualTo(200);
        JsonNode squad = r.json().get("squad");
        boolean foundReplacement = false;
        for (JsonNode mem : squad.get("members")) {
            if (mem.get("applicantId").asString().equals(kiran.toString())) {
                assertThat(mem.get("acquiredVia").asString()).isEqualTo("REPLACEMENT");
                foundReplacement = true;
            }
        }
        assertThat(foundReplacement).isTrue();
    }

    @Test
    public void squadMember404sForAnotherOrganizersTournament() {
        MiniAuction mine = setupMiniAuction("wdr-iso-a");
        MiniAuction theirs = setupMiniAuction("wdr-iso-b");
        start(theirs.organizer().api(), theirs.tid());
        UUID theirMember = seedSquadMember(theirs.tid(), theirs.teamIds().get(0), theirs.applicantIds().get(0), "BATSMAN", 100);

        ApiClient.Response r = mine.organizer().api()
                .post("/api/v1/tournaments/" + mine.tid() + "/squads/members/" + theirMember + "/withdraw", "{}");
        assertThat(r.status()).isEqualTo(404);
    }

    // ---- seeding helpers (direct SQL, mirroring ApprovalIT.seedApproved) ----

    private UUID seedApprovedApplicant(UUID tid, String name, String role, boolean bat, boolean bowl) {
        UUID id = UUID.randomUUID();
        jdbc.sql("""
                INSERT INTO applicant (id, tournament_id, name, phone, declared_batting, declared_bowling,
                    submitted_by, status, payment_verified_at, approved_role, approved_at)
                VALUES (:id, :tid, :name, '9000000000', :bat, :bowl, 'SELF', 'APPROVED', now(), :role, now())""")
                .param("id", id).param("tid", tid).param("name", name).param("bat", bat).param("bowl", bowl)
                .param("role", role).update();
        return id;
    }

    private UUID seedPaidApplicant(UUID tid, String name, boolean bat, boolean bowl) {
        UUID id = UUID.randomUUID();
        jdbc.sql("""
                INSERT INTO applicant (id, tournament_id, name, phone, declared_batting, declared_bowling,
                    submitted_by, status, payment_verified_at)
                VALUES (:id, :tid, :name, '9000000000', :bat, :bowl, 'SELF', 'PAYMENT_VERIFIED', now())""")
                .param("id", id).param("tid", tid).param("name", name).param("bat", bat).param("bowl", bowl).update();
        return id;
    }

    private void seedFinishedAuction(UUID tid) {
        jdbc.sql("INSERT INTO auction (tournament_id, status, round) VALUES (:tid, 'FINISHED', 1)").param("tid", tid).update();
    }

    private UUID seedSquadMember(UUID tid, UUID teamId, UUID applicantId, String role, int price) {
        UUID id = UUID.randomUUID();
        jdbc.sql("""
                INSERT INTO squad_member (id, tournament_id, team_id, applicant_id, role, price, acquired_via, round)
                VALUES (:id, :tid, :team, :applicant, :role, :price, 'BID', 1)""")
                .param("id", id).param("tid", tid).param("team", teamId).param("applicant", applicantId)
                .param("role", role).param("price", price).update();
        return id;
    }

    private java.util.List<UUID> teamIdsOf(ApiClient api, UUID tid) {
        java.util.List<UUID> out = new java.util.ArrayList<>();
        api.get("/api/v1/tournaments/" + tid + "/teams").json().forEach(t -> out.add(UUID.fromString(t.get("id").asString())));
        return out;
    }

    private void setRoleLimits(ApiClient api, UUID tid, int teamCount, int squadSize, int batMin, int batMax,
                              int bowlMin, int bowlMax, int arMin, int arMax) {
        JsonNode view = api.get("/api/v1/tournaments/" + tid + "/rules").json();
        var rules = (tools.jackson.databind.node.ObjectNode) tools.jackson.databind.json.JsonMapper.builder().build()
                .readTree(view.get("rules").toString());
        rules.put("format", "KNOCKOUT");
        rules.put("teamCount", teamCount);
        rules.put("squadSize", squadSize);
        rules.put("playingSide", 2);
        rules.put("oversPerSide", 2);
        rules.put("batMin", batMin);
        rules.put("batMax", batMax);
        rules.put("bowlMin", bowlMin);
        rules.put("bowlMax", bowlMax);
        rules.put("arMin", arMin);
        rules.put("arMax", arMax);
        rules.put("purse", 2000);
        rules.put("basePrice", 100);
        rules.put("minIncrement", 10);
        api.put("/api/v1/tournaments/" + tid + "/rules", rules.toString(), "If-Match", view.get("version").asString()).expect(200);
    }

    private JsonNode findByApplicantId(JsonNode candidates, UUID applicantId) {
        for (JsonNode c : candidates) {
            if (c.get("applicantId").asString().equals(applicantId.toString())) {
                return c;
            }
        }
        throw new AssertionError("Candidate not found: " + applicantId);
    }
}
