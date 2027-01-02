"""Module 7 Staging Rehearsal & Post-Restore Integrity Verifier.

Runs against the Docker Compose stack (default http://localhost:8080):
  1. Full 48-player tournament (6 teams x 8 players, LEAGUE_PLAYOFFS TOP2).
  2. Optional six captains, 36 or 42 first-round purchases and six automatic sales.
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
from rehearsal_screens import OUT as SCREENS, capture, open_screen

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
    ctx = browser.new_context(viewport={"width": 1280, "height": 800}, service_workers="block")
    page = ctx.new_page()

    page.goto(f"{BASE}/login")
    page.wait_for_selector("#username")

    username = os.environ["BOLIBAZZ_AUDIT_USERNAME"]
    password = os.environ["BOLIBAZZ_AUDIT_PASSWORD"]
    if os.environ.get("REHEARSAL_BOOTSTRAP") == "yes":
        from urllib.parse import urlsplit
        if urlsplit(BASE).hostname not in ("localhost", "127.0.0.1", "::1"):
            raise ValueError("Bootstrap requires an isolated local database")
        initial = os.environ["BOLIBAZZ_AUDIT_INITIAL_PASSWORD"]
        page.fill("#username", "admin")
        page.fill("#password", initial)
        page.click("button[type=submit]")
        page.wait_for_url("**/change-password")
        page.fill("#current", initial)
        changed = os.environ["BOLIBAZZ_AUDIT_CHANGED_PASSWORD"]
        page.fill("#next", changed)
        page.fill("#confirm-pw", changed)
        page.click("button[type=submit]")
        page.fill("#ou", username)
        page.fill("#od", "Staging Organizer")
        page.get_by_role("button", name="Create organizer & get setup link").click()
        link = page.get_by_role("textbox", name="One-time setup URL").input_value()
        ctx.close()
        ctx = browser.new_context(service_workers="block")
        page = ctx.new_page()
        page.goto(BASE + "/set-password?" + urlsplit(link).query)
        page.fill("#new-pw", password)
        page.fill("#confirm-pw", password)
        page.click("button[type=submit]")
        page.wait_for_url("**/login")

    page.fill("#username", username)
    page.fill("#password", password)
    page.click("button[type=submit]")
    page.wait_for_url(BASE + "/")
    return browser, ctx, page


def get_matches(ctx, tid: str) -> list:
    res = api_req(ctx, "GET", f"/api/v1/tournaments/{tid}/fixtures")
    return res["matches"] if isinstance(res, dict) else res


def score_match(ctx, tid: str, match: dict, home_runs: list, away_runs: list, do_correction: bool = False, viewer_code: str | None = None):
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
    if viewer_code:
        capture(ctx, BASE, 29, f"/t/{tid}/matches/{mid}/scoring")
    sv = api_req(ctx, "POST", f"{base}/toss",
                 {"wonByTeamId": home_id, "decision": "BAT"},
                 {"If-Match": str(sv["version"])})

    if viewer_code:
        capture(ctx, BASE, 7, f"/v/{viewer_code}/matches/{mid}",
                lambda page: page.locator(".mc-score-hero").first.wait_for())
        capture(ctx, BASE, 39, f"/v/{viewer_code}/big-screen?matchId={mid}")
    commentary = None
    live_commentary_out = os.environ.get("REHEARSAL_LIVE_COMMENTARY")
    if viewer_code and live_commentary_out:
        commentary = open_screen(ctx)
        commentary.goto(f"{BASE}/v/{viewer_code}/matches/{mid}/commentary")
        commentary.get_by_text("No balls recorded in this innings yet.").wait_for()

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
        if commentary and idx == 0:
            commentary.locator(".teamlist .ball-chip").first.wait_for()
            folder = Path(live_commentary_out)
            folder.mkdir(parents=True, exist_ok=True)
            for width in (360, 1440):
                commentary.set_viewport_size({"width": width, "height": 850})
                commentary.screenshot(path=folder / f"08-{width}.png", animations="disabled")
            commentary.close()
            print("[Visual] Live commentary showed the first delivery without reloading.", flush=True)
        if viewer_code and idx == 0:
            capture(ctx, BASE, 30, f"/t/{tid}/matches/{mid}/scoring",
                    lambda page: page.get_by_role("button", name="Wicket", exact=True).scroll_into_view_if_needed())
            def show_fielder(page):
                page.get_by_role("button", name="Wicket", exact=True).click()
                page.get_by_role("button", name="Caught", exact=True).click()
                page.get_by_label("Catcher").wait_for()
            capture(ctx, BASE, 31, f"/t/{tid}/matches/{mid}/scoring", show_fielder)
            capture(ctx, BASE, 8, f"/v/{viewer_code}/matches/{mid}/commentary",
                    lambda page: page.get_by_role("heading", name="Match commentary").wait_for())
            capture(ctx, BASE, 32, f"/t/{tid}/matches/{mid}/scoring",
                    lambda page: page.get_by_role("heading", name="Fielding", exact=True).scroll_into_view_if_needed())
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
        if sv["status"] != "LIVE" or (sv.get("target") is not None and sv["score"]["runs"] >= sv["target"]):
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
        sv = api_req(ctx, "POST", f"{base}/submit", {}, {"If-Match": str(sv["version"])})
    sv = api_req(ctx, "POST", f"{base}/confirm", {}, {"If-Match": str(sv["version"])})
    return sv


def verify_tournament(ctx, tid: str, viewer_code: str) -> dict:
    # 1. Verify auction / squads = 6 teams x 8 players = 48 players
    auction = api_req(ctx, "GET", f"/api/v1/tournaments/{tid}/auction")
    assert auction["status"] == "FINISHED", f"Expected FINISHED auction, got {auction['status']}"
    assert len(auction["teams"]) == 6
    for team in auction["teams"]:
        assert team["filled"] == 8 and team["pointsLeft"] >= 0
        assert sum(team["roleCounts"].values()) == 8
        assert all(1 <= n <= 4 for n in team["roleCounts"].values())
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
    assert final_match["winnerTeam"] in (final_match["homeTeam"], final_match["awayTeam"])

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
        "championResult": final_match["winnerTeam"]["name"],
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
            rehearsal_name += "-" + uuid.uuid4().hex[:6]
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
                "registrationFeeInr": 100, "photoRequired": False,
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

            capture(ctx, BASE, 14, "/#create-tournament",
                    lambda page: page.locator("#create-tournament").scroll_into_view_if_needed())
            capture(ctx, BASE, 2, f"/r/{reg_token}", lambda page: page.locator("form").first.wait_for())
            # Register 48 players (16 BAT, 16 BOWL, 16 AR)
            pub_ctx = browser.new_context(service_workers="block")
            roles = []
            for i in range(48):
                if i < 16:
                    bat, bowl, role = "true", "false", "BATSMAN"
                elif i < 32:
                    bat, bowl, role = "false", "true", "BOWLER"
                else:
                    bat, bowl, role = "true", "true", "ALL_ROUNDER"
                roles.append(role)
                if i == 0 and SCREENS:
                    def submit_player(page):
                        # The second viewport captures the submitted state without another registration.
                        if page.get_by_role("heading", name="Registration status").is_visible():
                            return
                        page.locator("#reg-name").fill("Staging Player 01")
                        page.locator("#reg-phone").fill("9870000100")
                        page.get_by_role("checkbox", name="Batting").check()
                        page.locator("button[type=submit]").click()
                        page.get_by_role("heading", name="Registration status").wait_for()
                    capture(pub_ctx, BASE, 3, f"/r/{reg_token}", submit_player, widths=(360,))
                    continue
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
                payment = api_req(ctx, "POST", f"/api/v1/tournaments/{tid}/applicants/{ap['id']}/verify-payment", {})
                assert not payment["alreadyRecorded"]
                if ap["declaredBatting"] and ap["declaredBowling"]:
                    role = "ALL_ROUNDER"
                elif ap["declaredBatting"]:
                    role = "BATSMAN"
                else:
                    role = "BOWLER"
                api_req(ctx, "POST", f"/api/v1/tournaments/{tid}/applicants/{ap['id']}/approve", {"role": role})

            print(f"[Rehearsal] 48 players registered & approved in {time.time()-t0:.1f}s", flush=True)

            if os.environ.get("REHEARSAL_DRAW") == "yes":
                path = f"/api/v1/tournaments/{tid}/captain-draw"
                captains = [a["id"] for a in sorted(apps, key=lambda a: a["name"])[::8]]
                command = {"action": "START", "owners": [f"Owner {n}" for n in range(6)],
                           "captains": captains, "manual": False}
                draw = api_req(ctx, "GET", path)
                auction_url = f"/t/{tid}/auction"
                def open_draw(page):
                    page.get_by_text("Chitthi draw", exact=False).first.click()
                    page.locator(".draw-pool, .chitthi").first.scroll_into_view_if_needed()
                capture(ctx, BASE, 17, auction_url, open_draw)
                stage_screens = {"OWNER": 18, "TEAM": 19, "CAPTAIN": 22, "REVEAL": 23, "COMPLETE": 24}
                captured_stages = set()
                for _ in range(24):
                    draw = api_req(ctx, "POST", path, command, {"If-Match": str(draw["version"])})
                    assert api_req(ctx, "GET", path) == draw
                    stage_screen = stage_screens.get(draw["stage"])
                    if stage_screen and stage_screen not in captured_stages:
                        capture(ctx, BASE, stage_screen, auction_url, open_draw)
                        captured_stages.add(stage_screen)
                        if stage_screen == 23:
                            def fullscreen_draw(page):
                                open_draw(page)
                                page.get_by_role("button", name="Toggle full screen").click()
                                page.locator(".chitthi:fullscreen").wait_for()
                            capture(ctx, BASE, 37, auction_url, fullscreen_draw)
                    if draw["stage"] == "TEAM" and os.environ.get("REHEARSAL_OWNER_INVITES") == "yes":
                        invitation = api_req(ctx, "POST", f"{path}/invitations", headers={"If-Match": str(draw["version"])})
                        owner_path = f"/api/v1/owner-draw/{tid}"
                        owner_headers = {"X-Draw-Invitation": invitation["token"], "If-Match": str(draw["version"])}
                        with browser.new_context(viewport={"width": 360, "height": 850}, service_workers="block") as owner:
                            owner.request.get(BASE + "/api/v1/auth/me")
                            step = api_req(owner, "GET", owner_path, headers=owner_headers)
                            assert step == {"version": draw["version"], "owner": draw["current"]["owner"], "stage": "TEAM"}
                            phone = owner.new_page()
                            phone.goto(f"{BASE}/owner-draw/{tid}#{invitation['token']}")
                            pick = phone.get_by_role("button", name="Draw team slip")
                            pick.wait_for()
                            if not draw["saved"]:
                                screen_dir = Path("tmp/screens2")
                                screen_dir.mkdir(parents=True, exist_ok=True)
                                phone.screenshot(path=screen_dir / "21-360.png", animations="disabled")
                            pick.click()
                            phone.get_by_text("Slip drawn. Look at the organizer’s screen for the result.", exact=True).wait_for()
                            assert owner.request.get(BASE + owner_path, headers=owner_headers).status == 404
                        draw = api_req(ctx, "GET", path)
                        assert draw["stage"] == "CAPTAIN"
                        if not draw["saved"]:
                            capture(ctx, BASE, 20, auction_url, open_draw)
                            capture(ctx, BASE, 22, auction_url, open_draw)
                    if draw["stage"] == "COMPLETE":
                        break
                    command = {"action": draw["stage"], "manual": False}
                assert draw["stage"] == "COMPLETE"
                for field in ("owner", "team", "captain"):
                    assert len({row[field] for row in draw["saved"]}) == 6
                print("[Rehearsal] Six unique owner, team and captain allocations persisted", flush=True)

            # Auction: sell 36 with captains or 42 without in Round 1, leave 6 unsold (2 per role) for Round 2 automatic sales
            capture(ctx, BASE, 25, f"/t/{tid}/auction")
            cur = api_req(ctx, "POST", f"/api/v1/tournaments/{tid}/auction/start", {})
            active_captured = False
            unsold_by_role = {"BATSMAN": 0, "BOWLER": 0, "ALL_ROUNDER": 0}
            sold_r1 = 0
            while cur["status"] != "FINISHED":
                if not cur.get("lot"):
                    cur = api_req(ctx, "POST", f"/api/v1/tournaments/{tid}/auction/next",
                                  {}, {"If-Match": str(cur["version"])})
                    continue
                lot = cur["lot"]
                if not active_captured:
                    capture(ctx, BASE, 26, f"/t/{tid}/auction")
                    capture(ctx, BASE, 27, f"/v/{viewer_code}/auction",
                            lambda page: page.locator(".lot-name").wait_for())
                    capture(ctx, BASE, 38, f"/v/{viewer_code}/big-screen")
                    active_captured = True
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
                        sold_display = None
                        if SCREENS and sold_r1 == 0:
                            sold_display = open_screen(ctx)
                            sold_display.set_viewport_size({"width": 360, "height": 850})
                            sold_display.goto(f"{BASE}/v/{viewer_code}/big-screen")
                            sold_display.locator(".lot-name").first.wait_for()
                        close_res = api_req(ctx, "POST", f"/api/v1/tournaments/{tid}/auction/lots/{lot['lotId']}/close",
                                            {}, {"If-Match": str(bid_res["version"])})
                        if sold_display:
                            sold_display.locator(".auction-banner").filter(has_text="SOLD").wait_for()
                            sold_display.screenshot(path=Path(SCREENS) / "28-360.png", animations="disabled")
                            sold_display.close()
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

            assert sold_r1 == (36 if os.environ.get("REHEARSAL_DRAW") == "yes" else 42)
            print(f"[Rehearsal] 48-player auction finished (R1 sold={sold_r1}, carried to R2={sum(unsold_by_role.values())}) in {time.time()-t0:.1f}s", flush=True)

            # Generate fixtures & score all 15 league matches + Final
            capture(ctx, BASE, 33, f"/t/{tid}/fixtures",
                    lambda page: page.get_by_role("button", name="Regenerate fixtures").click())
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
                score_match(ctx, tid, m, h_seq, a_seq, do_correction=(idx == 0),
                            viewer_code=viewer_code if idx == 0 else None)

            final_match = next(m for m in get_matches(ctx, tid) if m["slotLabel"] == "Final")
            score_match(ctx, tid, final_match,
                        [2, 2, 2, 1, 2, 1, 2, 1, 2, 1, 2, 1],
                        [1, 1, 0, 1, 1, 0, 1, 1, 0, 1, 1, 0],
                        do_correction=False)

            print(f"[Rehearsal] All 16 matches scored & Official in {time.time()-t0:.1f}s", flush=True)

            capture(ctx, BASE, 36, f"/v/{viewer_code}/awards",
                    lambda page: page.get_by_role("heading", name="Tournament leaders").wait_for())
            if SCREENS:
                from urllib.parse import quote
                squad = api_req(ctx, "GET", f"/api/v1/viewer/{viewer_code}/squads")[0]
                team_path = f"/v/{viewer_code}/squads/{quote(squad['teamName'], safe='')}"
                card = squad["members"][0]["shareCardPath"].rsplit("/", 1)[-1]
                capture(ctx, BASE, 10, team_path, lambda page: page.get_by_role("heading", name="Active roster").wait_for())
                capture(ctx, BASE, 4, f"{team_path}/players/{quote(card, safe='')}",
                        lambda page: page.get_by_role("heading", name="Squad details").wait_for())
            summary = verify_tournament(ctx, tid, viewer_code)
            summary["elapsedSeconds"] = round(time.time() - t0, 2)
            out_path = Path(os.environ.get("REHEARSAL_RESULT", str(Path(__file__).with_name("module7_rehearsal_result.json"))))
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
