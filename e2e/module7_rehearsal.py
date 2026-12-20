"""Module 7 Staging Rehearsal & Post-Restore Integrity Verifier.

Runs against the Docker Compose stack (default http://localhost:8080):
  1. Full 48-player tournament (6 teams x 8 players, LEAGUE_PLAYOFFS TOP2).
  2. Round 1 bidding (42 sold) + 6 unsold -> Round 2 automatic sales (AUTOMATIC_SALE / RANDOM_DRAW).
  3. 15 league matches + Final:
     - Match 1 includes a live ball correction (propose + approve) before Official result.
     - All matches submitted and confirmed Official.
  4. Public viewer standings, detail, outlook, leaderboards, and privacy check.
  5. Supports `--mode verify --tid <tid> --viewer-code <code>` for post-restore verification.
"""
import argparse
import json
import os
import sys
import time
import uuid
from pathlib import Path
from playwright.sync_api import sync_playwright

BASE = os.environ.get("BASE", "http://localhost:8080")


def api_req(ctx, method: str, path: str, body=None, headers=None):
    xsrf = ""
    for c in ctx.cookies():
        if c["name"] == "XSRF-TOKEN":
            xsrf = c["value"]
    hdrs = {"Accept": "application/json"}
    if method != "GET" and xsrf:
        hdrs["X-XSRF-TOKEN"] = xsrf
    if method == "POST":
        hdrs["Idempotency-Key"] = str(uuid.uuid4())
    if headers:
        hdrs.update(headers)
    opts = {"headers": hdrs}
    if body is not None:
        opts["data"] = body
    res = ctx.request.fetch(BASE + path, method=method, **opts)
    text = res.text()
    if not res.ok:
        raise RuntimeError(f"{method} {path} -> {res.status}: {text[:500]}")
    return json.loads(text) if text else None


def sign_in_organizer(p) -> tuple:
    browser = p.chromium.launch()
    ctx = browser.new_context(viewport={"width": 1280, "height": 800})
    page = ctx.new_page()

    page.goto(f"{BASE}/login")
    page.wait_for_selector("#username")

    configured_user = os.environ.get("BOLIBAZZ_AUDIT_USERNAME")
    configured_password = os.environ.get("BOLIBAZZ_AUDIT_PASSWORD")
    if configured_user and configured_password:
        page.fill("#username", configured_user)
        page.fill("#password", configured_password)
        page.click("button[type=submit]")
        page.wait_for_timeout(1000)
        if "/login" not in page.url:
            page.wait_for_selector("text=My tournaments")
            return browser, ctx, page

    # Try existing stagingorg first
    page.fill("#username", "stagingorg")
    page.fill("#password", "staging rehearsal pass 2026")
    page.click("button[type=submit]")
    page.wait_for_timeout(1000)

    if "/login" in page.url:
        # Sign in as admin (fresh or already rotated)
        page.fill("#username", "admin")
        page.fill("#password", "silly wicketkeeper 2026")
        page.click("button[type=submit]")
        page.wait_for_timeout(1000)
        if "/login" in page.url:
            page.fill("#username", "admin")
            page.fill("#password", "change-me-first")
            page.click("button[type=submit]")
            page.wait_for_url("**/change-password")
            page.fill("#current", "change-me-first")
            page.fill("#next", "silly wicketkeeper 2026")
            page.click("button[type=submit]")
        page.wait_for_selector("text=My tournaments")

        # Create stagingorg
        page.click("text=Admin")
        page.wait_for_selector("text=Add organizer")
        page.fill("#ou", "stagingorg")
        page.fill("#od", "Staging Organizer")
        page.fill("#op", "9876500077")
        page.click("button:has-text('Add organizer')")
        page.wait_for_selector(".code")
        org_pw = page.locator(".code").inner_text().strip()

        page.click("button:has-text('Sign out')")
        page.wait_for_url("**/login")
        page.fill("#username", "stagingorg")
        page.fill("#password", org_pw)
        page.click("button[type=submit]")
        page.wait_for_url("**/change-password")
        page.fill("#current", org_pw)
        page.fill("#next", "staging rehearsal pass 2026")
        page.click("button[type=submit]")

    page.wait_for_selector("text=My tournaments")
    return browser, ctx, page


def get_matches(ctx, tid: str) -> list:
    res = api_req(ctx, "GET", f"/api/v1/tournaments/{tid}/fixtures")
    return res["matches"] if isinstance(res, dict) else res


def score_match(ctx, tid: str, match: dict, home_runs: list, away_runs: list, do_correction: bool = False):
    mid = match["id"]
    home_id = match["homeTeam"]["teamId"]
    away_id = match["awayTeam"]["teamId"]

    h_elig = api_req(ctx, "GET", f"/api/v1/tournaments/{tid}/fixtures/{mid}/lineups/{home_id}/eligible-players")
    a_elig = api_req(ctx, "GET", f"/api/v1/tournaments/{tid}/fixtures/{mid}/lineups/{away_id}/eligible-players")

    r1 = api_req(ctx, "POST", f"/api/v1/tournaments/{tid}/fixtures/{mid}/lineups/{home_id}",
                 {"squadMemberIds": [x["squadMemberId"] for x in h_elig[:6]]},
                 {"If-Match": str(match["version"])})
    api_req(ctx, "POST", f"/api/v1/tournaments/{tid}/fixtures/{mid}/lineups/{away_id}",
            {"squadMemberIds": [x["squadMemberId"] for x in a_elig[:6]]},
            {"If-Match": str(r1["match"]["version"])})

    base = f"/api/v1/tournaments/{tid}/matches/{mid}/scoring"
    sv = api_req(ctx, "GET", base)
    sv = api_req(ctx, "POST", f"{base}/toss",
                 {"wonByTeamId": home_id, "decision": "BAT"},
                 {"If-Match": str(sv["version"])})

    ctrl_map = {0: "DOT", 1: "ONE", 2: "TWO"}
    correction_done = False

    for idx, r in enumerate(home_runs):
        if sv["status"] != "LIVE":
            break
        sv = api_req(ctx, "POST", f"{base}/balls", {
            "ballNumber": idx + 1,
            "control": ctrl_map[r],
            "runs": r,
            "strikerSquadMemberId": h_elig[0]["squadMemberId"],
            "nonStrikerSquadMemberId": h_elig[1]["squadMemberId"],
            "bowlerSquadMemberId": a_elig[idx // 6]["squadMemberId"],
        })
        if do_correction and idx == 1 and not correction_done:
            deliveries = api_req(ctx, "GET", f"{base}/deliveries")
            target_del = deliveries[-1]
            corr = api_req(ctx, "POST", f"{base}/corrections", {
                "deliveryId": target_del["id"],
                "proposedChange": {"runs": 2, "control": "TWO"},
                "reason": "Staging drill ball correction verification",
            })
            api_req(ctx, "POST", f"{base}/corrections/{corr['id']}/decide", {
                "approve": True,
                "approveVoid": False,
            })
            sv = api_req(ctx, "GET", base)
            correction_done = True

    if sv["currentInnings"] == "1" and sv["status"] == "LIVE":
        sv = api_req(ctx, "POST", f"{base}/end-innings", {}, {"If-Match": str(sv["version"])})

    for idx, r in enumerate(away_runs):
        if sv["status"] != "LIVE":
            break
        sv = api_req(ctx, "POST", f"{base}/balls", {
            "ballNumber": idx + 1,
            "control": ctrl_map[r],
            "runs": r,
            "strikerSquadMemberId": a_elig[0]["squadMemberId"],
            "nonStrikerSquadMemberId": a_elig[1]["squadMemberId"],
            "bowlerSquadMemberId": h_elig[idx // 6]["squadMemberId"],
        })

    if sv["status"] == "LIVE":
        sv = api_req(ctx, "POST", f"{base}/end-innings", {}, {"If-Match": str(sv["version"])})
    if sv["status"] in ("AWAITING_SUBMIT", "LIVE", "INNINGS_BREAK", "COMPLETED"):
        try:
            sv = api_req(ctx, "POST", f"{base}/submit", {}, {"If-Match": str(sv["version"])})
        except RuntimeError:
            pass
    sv = api_req(ctx, "POST", f"{base}/confirm", {}, {"If-Match": str(sv["version"])})
    return sv


def verify_tournament(ctx, tid: str, viewer_code: str) -> dict:
    # 1. Verify auction / squads = 6 teams x 8 players = 48 players
    auction = api_req(ctx, "GET", f"/api/v1/tournaments/{tid}/auction")
    assert auction["status"] == "FINISHED", f"Expected FINISHED auction, got {auction['status']}"
    total_squad_players = sum(t["filled"] for t in auction["teams"])
    assert total_squad_players == 48, f"Expected 48 squad players, got {total_squad_players}"

    history = api_req(ctx, "GET", f"/api/v1/tournaments/{tid}/auction/history?limit=500")
    event_types = [e["type"] for e in history]
    assert "ROUND_2_STARTED" in event_types, "Missing ROUND_2_STARTED in auction history"
    auto_sales = [e for e in history if e["type"] == "AUTOMATIC_SALE"]
    assert len(auto_sales) >= 1, f"Expected >= 1 AUTOMATIC_SALE in Round 2, got {len(auto_sales)}"

    # 2. Verify all 16 matches (15 league + Final) are Official
    matches = get_matches(ctx, tid)
    assert len(matches) == 16, f"Expected 16 matches, got {len(matches)}"
    official_count = sum(1 for m in matches if m.get("status") == "OFFICIAL")
    assert official_count == 16, f"Expected 16 OFFICIAL matches, got {official_count}"
    final_match = next(m for m in matches if m.get("slotLabel") == "Final")

    # 3. Verify public viewer endpoints (no auth needed) & privacy
    pub_ctx = ctx.browser.new_context()
    try:
        v_standings = api_req(pub_ctx, "GET", f"/api/v1/viewer/{viewer_code}/standings")
        v_detail = api_req(pub_ctx, "GET", f"/api/v1/viewer/{viewer_code}/standings/detail")
        v_outlook = api_req(pub_ctx, "GET", f"/api/v1/viewer/{viewer_code}/outlook")
        v_leaders = api_req(pub_ctx, "GET", f"/api/v1/viewer/{viewer_code}/leaderboards")

        assert len(v_standings) == 6, f"Expected 6 teams in viewer standings, got {len(v_standings)}"
        total_played = sum(r["played"] for r in v_standings)
        assert total_played == 30, f"Expected 30 team-matches played across 15 league matches, got {total_played}"

        blob = json.dumps({"s": v_standings, "d": v_detail, "o": v_outlook, "l": v_leaders}).lower()
        for forbidden in ("\"phone\"", "registrationfee", "refund", "pendingapplicants"):
            assert forbidden not in blob, f"Privacy leak in public viewer payload: {forbidden}"
    finally:
        pub_ctx.close()

    return {
        "tid": tid,
        "viewerCode": viewer_code,
        "totalSquadPlayers": total_squad_players,
        "round2AutoSales": len(auto_sales),
        "officialMatches": official_count,
        "championResult": final_match.get("resultText"),
        "topStandings": [
            {"team": r["teamName"], "played": r["played"], "won": r["won"], "points": r["points"], "nrr": r["nrr"]}
            for r in v_standings
        ],
    }


def run_rehearsal():
    t0 = time.time()
    rehearsal_name = f"Module 7 Staging Cup 2026 - {time.strftime('%Y%m%d-%H%M%S')}"
    with sync_playwright() as p:
        browser, ctx, page = sign_in_organizer(p)
        try:
            # Rehearsals use a unique name so an incomplete prior run is never deleted or mutated.
            for et in api_req(ctx, "GET", "/api/v1/tournaments"):
                if et["name"] == rehearsal_name:
                    detail = api_req(ctx, "GET", f"/api/v1/tournaments/{et['id']}")
                    api_req(ctx, "DELETE", f"/api/v1/tournaments/{et['id']}",
                            headers={"If-Match": str(detail["version"])})

            created = api_req(ctx, "POST", "/api/v1/tournaments", {"name": rehearsal_name})
            tid = created["id"]

            rules_v = api_req(ctx, "GET", f"/api/v1/tournaments/{tid}/rules")
            rules = rules_v["rules"]
            rules.update({
                "format": "LEAGUE_PLAYOFFS",
                "playoffFormat": "TOP2",
                "teamCount": 6,
                "squadSize": 8,
                "playingSide": 6,
                "oversPerSide": 2,
                "batMin": 1, "batMax": 4,
                "bowlMin": 1, "bowlMax": 4,
                "arMin": 1, "arMax": 4,
                "purse": 5000, "basePrice": 100, "minIncrement": 50,
                "registrationFeeInr": 0, "photoRequired": False,
            })
            api_req(ctx, "PUT", f"/api/v1/tournaments/{tid}/rules", rules, {"If-Match": str(rules_v["version"])})

            teams_cfg = [
                ("Mumbai Mavericks", "MUM"),
                ("Delhi Daredevils", "DEL"),
                ("Chennai Chargers", "CHE"),
                ("Bengaluru Blazers", "BLR"),
                ("Kolkata Knights", "KOL"),
                ("Hyderabad Hawks", "HYD"),
            ]
            teams = api_req(ctx, "GET", f"/api/v1/tournaments/{tid}/teams")
            for idx, (tname, tcode) in enumerate(teams_cfg):
                t = teams[idx]
                api_req(ctx, "PATCH", f"/api/v1/tournaments/{tid}/teams/{t['id']}",
                        {"name": tname, "shortCode": tcode}, {"If-Match": str(t["version"])})

            access = api_req(ctx, "GET", f"/api/v1/tournaments/{tid}/access")
            viewer_code = access["viewerCode"]
            reg_token = access["registrationUrl"].rstrip("/").split("/")[-1]

            # Register 48 players (16 BAT, 16 BOWL, 16 AR)
            pub_ctx = browser.new_context()
            roles = []
            for i in range(48):
                if i < 16:
                    bat, bowl, role = "true", "false", "BATSMAN"
                elif i < 32:
                    bat, bowl, role = "false", "true", "BOWLER"
                else:
                    bat, bowl, role = "true", "true", "ALL_ROUNDER"
                roles.append(role)
                while True:
                    res = pub_ctx.request.post(f"{BASE}/api/v1/register/{reg_token}", multipart={
                        "name": f"Staging Player {i+1:02d}",
                        "phone": f"9870000{i+100:03d}",
                        "declaredBatting": bat,
                        "declaredBowling": bowl,
                        "submittedBy": "SELF",
                    })
                    if res.status != 429:
                        break
                    print(f"[Rehearsal] registration rate-limited at player {i+1}; waiting 61s", flush=True)
                    time.sleep(61)
                assert res.ok, f"Register player {i+1} failed: {res.status} {res.text()}"
            pub_ctx.close()

            apps = api_req(ctx, "GET", f"/api/v1/tournaments/{tid}/applicants")
            assert len(apps) == 48, f"Expected 48 applicants, got {len(apps)}"
            for idx, ap in enumerate(apps):
                api_req(ctx, "POST", f"/api/v1/tournaments/{tid}/applicants/{ap['id']}/verify-payment", {})
                if ap["declaredBatting"] and ap["declaredBowling"]:
                    role = "ALL_ROUNDER"
                elif ap["declaredBatting"]:
                    role = "BATSMAN"
                else:
                    role = "BOWLER"
                api_req(ctx, "POST", f"/api/v1/tournaments/{tid}/applicants/{ap['id']}/approve", {"role": role})

            print(f"[Rehearsal] 48 players registered & approved in {time.time()-t0:.1f}s", flush=True)

            # Auction: sell 42 in Round 1, leave 6 unsold (2 per role) for Round 2 automatic sales
            cur = api_req(ctx, "POST", f"/api/v1/tournaments/{tid}/auction/start", {})
            unsold_by_role = {"BATSMAN": 0, "BOWLER": 0, "ALL_ROUNDER": 0}
            sold_r1 = 0
            while cur["status"] != "FINISHED":
                if not cur.get("lot"):
                    cur = api_req(ctx, "POST", f"/api/v1/tournaments/{tid}/auction/next",
                                  {}, {"If-Match": str(cur["version"])})
                    continue
                lot = cur["lot"]
                if cur["round"] == 1:
                    role = lot["role"]
                    if unsold_by_role.get(role, 0) < 2:
                        # Pass unsold to Round 2
                        unsold_by_role[role] = unsold_by_role.get(role, 0) + 1
                        close_res = api_req(ctx, "POST", f"/api/v1/tournaments/{tid}/auction/lots/{lot['lotId']}/close",
                                            {}, {"If-Match": str(cur["version"])})
                        cur = close_res["state"]
                    else:
                        eligible = [tm for tm in cur["teams"] if not tm.get("blockedCode")]
                        buyer = eligible[sold_r1 % len(eligible)]["teamId"]
                        bid_res = api_req(ctx, "POST", f"/api/v1/tournaments/{tid}/auction/lots/{lot['lotId']}/bids",
                                          {"teamId": buyer, "amount": lot["nextValidBid"]},
                                          {"If-Match": str(cur["version"])})
                        close_res = api_req(ctx, "POST", f"/api/v1/tournaments/{tid}/auction/lots/{lot['lotId']}/close",
                                            {}, {"If-Match": str(bid_res["version"])})
                        cur = close_res["state"]
                        sold_r1 += 1
                else:
                    # Round 2: close without bid so Round 2 automatic sales / random draw places remaining
                    close_res = api_req(ctx, "POST", f"/api/v1/tournaments/{tid}/auction/lots/{lot['lotId']}/close",
                                        {}, {"If-Match": str(cur["version"])})
                    cur = close_res["state"]

                if cur["status"] != "FINISHED" and not cur.get("lot"):
                    cur = api_req(ctx, "POST", f"/api/v1/tournaments/{tid}/auction/next",
                                  {}, {"If-Match": str(cur["version"])})

            print(f"[Rehearsal] 48-player auction finished (R1 sold={sold_r1}, R2 unsold={sum(unsold_by_role.values())}) in {time.time()-t0:.1f}s", flush=True)

            # Generate fixtures & score all 15 league matches + Final
            regen = api_req(ctx, "POST", f"/api/v1/tournaments/{tid}/fixtures/regenerate", {})
            league_matches = [m for m in regen["matches"] if m["stage"] == "LEAGUE"]
            assert len(league_matches) == 15, f"Expected 15 league matches, got {len(league_matches)}"

            rank_map = {name: idx for idx, (name, _) in enumerate(teams_cfg)}
            for idx, m in enumerate(league_matches):
                # Deterministic winner by team rank so Top 2 is unambiguous
                h_rank = rank_map.get(m["homeTeam"]["name"], 0)
                a_rank = rank_map.get(m["awayTeam"]["name"], 1)
                win_seq = [2, 2, 1, 2, 1, 2, 1, 2, 1, 1, 2, 1]
                lose_seq = [1, 1, 0, 1, 1, 0, 1, 0, 1, 1, 0, 1]
                if h_rank < a_rank:
                    h_seq, a_seq = win_seq, lose_seq
                else:
                    h_seq, a_seq = lose_seq, win_seq
                score_match(ctx, tid, m, h_seq, a_seq, do_correction=(idx == 0))

            final_match = next(m for m in get_matches(ctx, tid) if m["slotLabel"] == "Final")
            score_match(ctx, tid, final_match,
                        [2, 2, 2, 1, 2, 1, 2, 1, 2, 1, 2, 1],
                        [1, 1, 0, 1, 1, 0, 1, 1, 0, 1, 1, 0],
                        do_correction=False)

            print(f"[Rehearsal] All 16 matches scored & Official in {time.time()-t0:.1f}s", flush=True)

            summary = verify_tournament(ctx, tid, viewer_code)
            summary["elapsedSeconds"] = round(time.time() - t0, 2)
            out_path = Path(__file__).resolve().parent / "module7_rehearsal_result.json"
            out_path.write_text(json.dumps(summary, indent=2), encoding="utf-8")
            print(json.dumps(summary, indent=2), flush=True)
        finally:
            browser.close()


def run_verify(tid: str, viewer_code: str):
    with sync_playwright() as p:
        browser, ctx, _ = sign_in_organizer(p)
        try:
            summary = verify_tournament(ctx, tid, viewer_code)
            print("POST-RESTORE VERIFY OK:")
            print(json.dumps(summary, indent=2), flush=True)
        finally:
            browser.close()


if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    parser.add_argument("--mode", choices=["rehearsal", "verify"], default="rehearsal")
    parser.add_argument("--tid", default="")
    parser.add_argument("--viewer-code", default="")
    args = parser.parse_args()
    if args.mode == "verify":
        if not args.tid or not args.viewer_code:
            print("Error: --tid and --viewer-code are required for verify mode", file=sys.stderr)
            sys.exit(2)
        run_verify(args.tid, args.viewer_code)
    else:
        run_rehearsal()
