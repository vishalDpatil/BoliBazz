"""Multi-Agent BBL & IPL End-to-End Simulation & DEMO Artifact Capture.

Runs 3 concurrent Playwright browser roles against http://localhost:8080:
  1. League Manager (desktop 1440x900) -> DEMO/videos/manager_flow.webm
  2. Player (mobile 430x900)          -> DEMO/videos/player_flow.webm
  3. Home Viewer (desktop 1280x800)    -> DEMO/videos/viewer_flow.webm

Captures key-state screenshots to DEMO/screenshots/ and writes structured
tournament results to DEMO/simulation_results.json.
"""
import json
import os
import shutil
import sys
import threading
import time
import uuid
from pathlib import Path
from playwright.sync_api import sync_playwright

BASE = os.environ.get("BASE", "http://localhost:8080")
ROOT = Path(__file__).resolve().parent.parent
DEMO = ROOT / "DEMO"
SHOTS = DEMO / "screenshots"
VIDEOS = DEMO / "videos"
PHOTO = ROOT / "app" / "src" / "test" / "resources" / "images" / "rotated-phone.jpg"

SHOTS.mkdir(parents=True, exist_ok=True)
VIDEOS.mkdir(parents=True, exist_ok=True)

# Clean old demo artifacts
for f in SHOTS.glob("*.png"):
    f.unlink()
for f in VIDEOS.glob("*.webm"):
    f.unlink()

# Synchronization events between concurrent agents
bbl_reg_ready = threading.Event()
bbl_players_registered = threading.Event()
bbl_live_ready = threading.Event()
bbl_done = threading.Event()

ipl_reg_ready = threading.Event()
ipl_players_registered = threading.Event()
ipl_live_ready = threading.Event()
ipl_done = threading.Event()

shared = {
    "bbl": {},
    "ipl": {},
    "errors": [],
    "screenshots": [],
}
lock = threading.Lock()


def record_error(who: str, msg: str):
    with lock:
        shared["errors"].append(f"[{who}] {msg}")
        print(f"ERROR [{who}] {msg}", flush=True)


def save_shot(page, filename: str, full_page: bool = True):
    path = SHOTS / filename
    page.screenshot(path=str(path), full_page=full_page)
    with lock:
        shared["screenshots"].append(filename)
    print(f"SHOT {filename}", flush=True)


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
        raise RuntimeError(f"{method} {path} -> {res.status}: {text[:400]}")
    return json.loads(text) if text else None


def get_matches(ctx, tid: str) -> list:
    res = api_req(ctx, "GET", f"/api/v1/tournaments/{tid}/fixtures")
    return res["matches"] if isinstance(res, dict) else res


def score_match_api(ctx, tid: str, match: dict, home_runs_seq: list, away_runs_seq: list, venue: str = None):
    """Score a complete 2-over-per-side match via API and confirm Official result."""
    mid = match["id"]
    home_id = match["homeTeam"]["teamId"]
    away_id = match["awayTeam"]["teamId"]

    if venue:
        api_req(ctx, "PATCH", f"/api/v1/tournaments/{tid}/fixtures/{mid}",
                {"venue": venue}, {"If-Match": str(match["version"])})
        # Refresh match version
        match = next(m for m in get_matches(ctx, tid) if m["id"] == mid)

    h_elig = api_req(ctx, "GET", f"/api/v1/tournaments/{tid}/fixtures/{mid}/lineups/{home_id}/eligible-players")
    a_elig = api_req(ctx, "GET", f"/api/v1/tournaments/{tid}/fixtures/{mid}/lineups/{away_id}/eligible-players")

    r1 = api_req(ctx, "POST", f"/api/v1/tournaments/{tid}/fixtures/{mid}/lineups/{home_id}",
                 {"squadMemberIds": [h_elig[0]["squadMemberId"], h_elig[1]["squadMemberId"]]},
                 {"If-Match": str(match["version"])})
    api_req(ctx, "POST", f"/api/v1/tournaments/{tid}/fixtures/{mid}/lineups/{away_id}",
            {"squadMemberIds": [a_elig[0]["squadMemberId"], a_elig[1]["squadMemberId"]]},
            {"If-Match": str(r1["match"]["version"])})

    base = f"/api/v1/tournaments/{tid}/matches/{mid}/scoring"
    sv = api_req(ctx, "GET", base)
    sv = api_req(ctx, "POST", f"{base}/toss",
                 {"wonByTeamId": home_id, "decision": "BAT"},
                 {"If-Match": str(sv["version"])})

    ctrl_map = {0: "DOT", 1: "ONE", 2: "TWO"}

    # Innings 1: home bats, away bowls
    for idx, r in enumerate(home_runs_seq):
        if sv["status"] != "LIVE":
            break
        sv = api_req(ctx, "POST", f"{base}/balls", {
            "ballNumber": idx + 1,
            "control": ctrl_map[r],
            "runs": r,
            "strikerSquadMemberId": h_elig[0]["squadMemberId"],
            "nonStrikerSquadMemberId": h_elig[1]["squadMemberId"],
            "bowlerSquadMemberId": a_elig[0]["squadMemberId"],
        })

    if sv["currentInnings"] == "1" and sv["status"] == "LIVE":
        sv = api_req(ctx, "POST", f"{base}/end-innings", {}, {"If-Match": str(sv["version"])})

    # Innings 2: away bats, home bowls
    for idx, r in enumerate(away_runs_seq):
        if sv["status"] != "LIVE":
            break
        sv = api_req(ctx, "POST", f"{base}/balls", {
            "ballNumber": idx + 1,
            "control": ctrl_map[r],
            "runs": r,
            "strikerSquadMemberId": a_elig[0]["squadMemberId"],
            "nonStrikerSquadMemberId": a_elig[1]["squadMemberId"],
            "bowlerSquadMemberId": h_elig[0]["squadMemberId"],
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


def run_manager():
    print("[Manager] Starting...", flush=True)
    tmp_vid = VIDEOS / "tmp_manager"
    tmp_vid.mkdir(exist_ok=True)
    try:
        with sync_playwright() as p:
            browser = p.chromium.launch()
            ctx = browser.new_context(
                viewport={"width": 1440, "height": 900},
                record_video_dir=str(tmp_vid),
                record_video_size={"width": 1440, "height": 900},
            )
            page = ctx.new_page()
            page.on("pageerror", lambda e: record_error("Manager", f"pageerror: {e}"))

            # 1. Sign in as League Manager (or bootstrap via admin on fresh DB)
            page.goto(f"{BASE}/login")
            page.wait_for_selector("#username")
            save_shot(page, "01_landing_futuristic.png")

            page.fill("#username", "leaguemgr")
            page.fill("#password", "cricket league manager 2026")
            page.click("button[type=submit]")
            page.wait_for_timeout(1200)
            if "/login" in page.url:
                page.fill("#username", "admin")
                page.fill("#password", "silly wicketkeeper 2026")
                page.click("button[type=submit]")
                page.wait_for_timeout(1200)
                if "/login" in page.url:
                    page.fill("#username", "admin")
                    page.fill("#password", "change-me-first")
                    page.click("button[type=submit]")
                    page.wait_for_url("**/change-password")
                    page.fill("#current", "change-me-first")
                    page.fill("#next", "silly wicketkeeper 2026")
                    page.click("button[type=submit]")
                page.wait_for_selector("text=My tournaments")

                page.click("text=Admin")
                page.wait_for_selector("text=Add organizer")
                page.fill("#ou", "leaguemgr")
                page.fill("#od", "League Manager")
                page.fill("#op", "9876543210")
                page.click("button:has-text('Add organizer')")
                page.wait_for_selector(".code")
                mgr_pw = page.locator(".code").inner_text().strip()

                page.click("button:has-text('Sign out')")
                page.wait_for_url("**/login")
                page.fill("#username", "leaguemgr")
                page.fill("#password", mgr_pw)
                page.click("button[type=submit]")
                page.wait_for_url("**/change-password")
                page.fill("#current", mgr_pw)
                page.fill("#next", "cricket league manager 2026")
                page.click("button[type=submit]")
            page.wait_for_selector("text=My tournaments")

            # Clean up any leftover tournaments from prior aborted runs
            existing = api_req(ctx, "GET", "/api/v1/tournaments")
            for et in existing:
                if et["name"] in ("BBL 2026", "IPL 2026"):
                    detail = api_req(ctx, "GET", f"/api/v1/tournaments/{et['id']}")
                    api_req(ctx, "DELETE", f"/api/v1/tournaments/{et['id']}",
                            headers={"If-Match": str(detail["version"])})
            page.reload()
            page.wait_for_selector("#tname")

            # =========================================================
            # TOURNAMENT 1: BBL 2026 (TOP2 Playoffs)
            # =========================================================
            page.fill("#tname", "BBL 2026")
            page.click("button:has-text('Create tournament')")
            page.wait_for_url("**/setup")
            page.wait_for_selector("#f-teamCount")
            bbl_tid = page.url.split("/t/")[1].split("/")[0]

            rules_v = api_req(ctx, "GET", f"/api/v1/tournaments/{bbl_tid}/rules")
            rules = rules_v["rules"]
            rules.update({
                "format": "LEAGUE_PLAYOFFS",
                "playoffFormat": "TOP2",
                "teamCount": 4,
                "squadSize": 2,
                "playingSide": 2,
                "oversPerSide": 2,
                "batMin": 0, "batMax": 2,
                "bowlMin": 0, "bowlMax": 2,
                "arMin": 0, "arMax": 2,
                "purse": 2000, "basePrice": 100, "minIncrement": 50,
                "registrationFeeInr": 0, "photoRequired": False,
            })
            api_req(ctx, "PUT", f"/api/v1/tournaments/{bbl_tid}/rules", rules, {"If-Match": str(rules_v["version"])})

            bbl_teams_cfg = [
                ("Perth Scorchers", "SCO"),
                ("Sydney Sixers", "SIX"),
                ("Melbourne Stars", "STA"),
                ("Brisbane Heat", "HEA"),
            ]
            teams = api_req(ctx, "GET", f"/api/v1/tournaments/{bbl_tid}/teams")
            for idx, (tname, tcode) in enumerate(bbl_teams_cfg):
                t = teams[idx]
                api_req(ctx, "PATCH", f"/api/v1/tournaments/{bbl_tid}/teams/{t['id']}",
                        {"name": tname, "shortCode": tcode}, {"If-Match": str(t["version"])})

            access = api_req(ctx, "GET", f"/api/v1/tournaments/{bbl_tid}/access")
            shared["bbl"]["tid"] = bbl_tid
            shared["bbl"]["viewer_code"] = access["viewerCode"]
            shared["bbl"]["reg_token"] = access["registrationUrl"].rstrip("/").split("/")[-1]

            page.reload()
            page.wait_for_selector("#f-teamCount")
            save_shot(page, "03_manager_console.png")

            print(f"[Manager] BBL created ({bbl_tid}), waiting for Player registration...", flush=True)
            bbl_reg_ready.set()
            assert bbl_players_registered.wait(timeout=120), "Timed out waiting for BBL player registration"

            # Approve all BBL players
            apps = api_req(ctx, "GET", f"/api/v1/tournaments/{bbl_tid}/applicants")
            for ap in apps:
                api_req(ctx, "POST", f"/api/v1/tournaments/{bbl_tid}/applicants/{ap['id']}/verify-payment", {})
                if ap["declaredBatting"] and ap["declaredBowling"]:
                    role = "ALL_ROUNDER"
                elif ap["declaredBatting"]:
                    role = "BATSMAN"
                else:
                    role = "BOWLER"
                api_req(ctx, "POST", f"/api/v1/tournaments/{bbl_tid}/applicants/{ap['id']}/approve", {"role": role})

            # Run BBL Auction
            cur = api_req(ctx, "POST", f"/api/v1/tournaments/{bbl_tid}/auction/start", {})
            shot_auction_taken = False
            while cur["status"] != "FINISHED":
                if not cur.get("lot"):
                    cur = api_req(ctx, "POST", f"/api/v1/tournaments/{bbl_tid}/auction/next",
                                  {}, {"If-Match": str(cur["version"])})
                    continue
                lot = cur["lot"]
                eligible = [tm for tm in cur["teams"] if not tm.get("blockedCode")]
                buyer = eligible[0]["teamId"]
                bid_res = api_req(ctx, "POST", f"/api/v1/tournaments/{bbl_tid}/auction/lots/{lot['lotId']}/bids",
                                  {"teamId": buyer, "amount": lot["nextValidBid"]},
                                  {"If-Match": str(cur["version"])})
                if not shot_auction_taken:
                    page.goto(f"{BASE}/t/{bbl_tid}/auction")
                    page.wait_for_selector(".lot-stage")
                    save_shot(page, "04_live_auction_stage.png")
                    shot_auction_taken = True
                close_res = api_req(ctx, "POST", f"/api/v1/tournaments/{bbl_tid}/auction/lots/{lot['lotId']}/close",
                                    {}, {"If-Match": str(bid_res["version"])})
                cur = close_res["state"]
                if cur["status"] != "FINISHED":
                    cur = api_req(ctx, "POST", f"/api/v1/tournaments/{bbl_tid}/auction/next",
                                  {}, {"If-Match": str(cur["version"])})

            # Generate BBL fixtures
            regen = api_req(ctx, "POST", f"/api/v1/tournaments/{bbl_tid}/fixtures/regenerate", {})
            bbl_venues = ["Optus Stadium, Perth", "SCG, Sydney", "MCG, Melbourne", "The Gabba, Brisbane"]
            league_matches = [m for m in regen["matches"] if m["stage"] == "LEAGUE"]

            # Deterministic scores (box cricket: DOT=0, ONE=1, TWO=2) so SCO & SIX finish top 2
            score_patterns = [
                ([2, 2, 1, 2, 1, 2], [1, 1, 0, 1, 1, 0]),
                ([2, 2, 2, 1, 2, 1], [1, 1, 1, 0, 1, 1]),
                ([1, 1, 2, 0, 1, 1], [2, 2, 2, 1, 0, 0]),
                ([2, 1, 2, 2, 1, 2], [1, 0, 1, 1, 0, 1]),
                ([1, 0, 1, 1, 1, 0], [2, 2, 1, 0, 0, 0]),
                ([2, 2, 1, 2, 2, 1], [1, 1, 1, 0, 1, 1]),
            ]
            for idx, m in enumerate(league_matches):
                h_seq, a_seq = score_patterns[idx % len(score_patterns)]
                score_match_api(ctx, bbl_tid, m, h_seq, a_seq, bbl_venues[idx % len(bbl_venues)])
                if idx == 2:
                    bbl_live_ready.set()

            # Refresh fixtures to get resolved Final!
            bbl_final = next(m for m in get_matches(ctx, bbl_tid) if m["slotLabel"] == "Final")
            # Score BBL Final and capture live scoring UI screenshot
            mid = bbl_final["id"]
            home_id = bbl_final["homeTeam"]["teamId"]
            away_id = bbl_final["awayTeam"]["teamId"]
            api_req(ctx, "PATCH", f"/api/v1/tournaments/{bbl_tid}/fixtures/{mid}",
                    {"venue": "Optus Stadium, Perth"}, {"If-Match": str(bbl_final["version"])})
            bbl_final = next(m for m in get_matches(ctx, bbl_tid) if m["id"] == mid)
            h_elig = api_req(ctx, "GET", f"/api/v1/tournaments/{bbl_tid}/fixtures/{mid}/lineups/{home_id}/eligible-players")
            a_elig = api_req(ctx, "GET", f"/api/v1/tournaments/{bbl_tid}/fixtures/{mid}/lineups/{away_id}/eligible-players")
            r1 = api_req(ctx, "POST", f"/api/v1/tournaments/{bbl_tid}/fixtures/{mid}/lineups/{home_id}",
                         {"squadMemberIds": [h_elig[0]["squadMemberId"], h_elig[1]["squadMemberId"]]},
                         {"If-Match": str(bbl_final["version"])})
            api_req(ctx, "POST", f"/api/v1/tournaments/{bbl_tid}/fixtures/{mid}/lineups/{away_id}",
                    {"squadMemberIds": [a_elig[0]["squadMemberId"], a_elig[1]["squadMemberId"]]},
                    {"If-Match": str(r1["match"]["version"])})
            base = f"/api/v1/tournaments/{bbl_tid}/matches/{mid}/scoring"
            sv = api_req(ctx, "GET", base)
            sv = api_req(ctx, "POST", f"{base}/toss", {"wonByTeamId": home_id, "decision": "BAT"}, {"If-Match": str(sv["version"])})
            for idx, r in enumerate([2, 2, 1, 2, 2, 1]):
                sv = api_req(ctx, "POST", f"{base}/balls", {
                    "ballNumber": idx + 1,
                    "control": {0: "DOT", 1: "ONE", 2: "TWO"}[r],
                    "runs": r,
                    "strikerSquadMemberId": h_elig[0]["squadMemberId"],
                    "nonStrikerSquadMemberId": h_elig[1]["squadMemberId"],
                    "bowlerSquadMemberId": a_elig[0]["squadMemberId"],
                })
            # Capture live scoring UI!
            page.goto(f"{BASE}/t/{bbl_tid}/matches/{mid}/scoring")
            page.wait_for_selector(".mc-scorebug")
            save_shot(page, "05_live_match_scoring.png")

            sv = api_req(ctx, "POST", f"{base}/end-innings", {}, {"If-Match": str(sv["version"])})
            for idx, r in enumerate([1, 1, 0, 1, 1, 0]):
                sv = api_req(ctx, "POST", f"{base}/balls", {
                    "ballNumber": idx + 1,
                    "control": {0: "DOT", 1: "ONE", 2: "TWO"}[r],
                    "runs": r,
                    "strikerSquadMemberId": a_elig[0]["squadMemberId"],
                    "nonStrikerSquadMemberId": a_elig[1]["squadMemberId"],
                    "bowlerSquadMemberId": h_elig[0]["squadMemberId"],
                })
            sv = api_req(ctx, "POST", f"{base}/submit", {}, {"If-Match": str(sv["version"])})
            sv = api_req(ctx, "POST", f"{base}/confirm", {}, {"If-Match": str(sv["version"])})

            bbl_standings = api_req(ctx, "GET", f"/api/v1/tournaments/{bbl_tid}/standings")
            bbl_leaders = api_req(ctx, "GET", f"/api/v1/tournaments/{bbl_tid}/leaderboards")
            bbl_final_row = next(m for m in get_matches(ctx, bbl_tid) if m["slotLabel"] == "Final")
            shared["bbl"]["standings"] = bbl_standings
            shared["bbl"]["leaderboards"] = bbl_leaders
            shared["bbl"]["final"] = bbl_final_row
            print(f"[Manager] BBL Complete! Champion: {bbl_final_row.get('resultText')}", flush=True)
            bbl_done.set()

            # =========================================================
            # TOURNAMENT 2: IPL 2026 (IPL 4-Team Playoffs)
            # =========================================================
            page.goto(f"{BASE}/")
            page.wait_for_selector("#tname")
            page.fill("#tname", "IPL 2026")
            page.click("button:has-text('Create tournament')")
            page.wait_for_url("**/setup")
            page.wait_for_selector("#f-teamCount")
            ipl_tid = page.url.split("/t/")[1].split("/")[0]

            rules_v = api_req(ctx, "GET", f"/api/v1/tournaments/{ipl_tid}/rules")
            rules = rules_v["rules"]
            rules.update({
                "format": "LEAGUE_PLAYOFFS",
                "playoffFormat": "IPL",
                "teamCount": 4,
                "squadSize": 2,
                "playingSide": 2,
                "oversPerSide": 2,
                "batMin": 0, "batMax": 2,
                "bowlMin": 0, "bowlMax": 2,
                "arMin": 0, "arMax": 2,
                "purse": 2000, "basePrice": 100, "minIncrement": 50,
                "registrationFeeInr": 0, "photoRequired": False,
            })
            api_req(ctx, "PUT", f"/api/v1/tournaments/{ipl_tid}/rules", rules, {"If-Match": str(rules_v["version"])})

            ipl_teams_cfg = [
                ("Mumbai Indians", "MI"),
                ("Chennai Super Kings", "CSK"),
                ("Royal Challengers", "RCB"),
                ("Kolkata Knight Riders", "KKR"),
            ]
            teams = api_req(ctx, "GET", f"/api/v1/tournaments/{ipl_tid}/teams")
            for idx, (tname, tcode) in enumerate(ipl_teams_cfg):
                t = teams[idx]
                api_req(ctx, "PATCH", f"/api/v1/tournaments/{ipl_tid}/teams/{t['id']}",
                        {"name": tname, "shortCode": tcode}, {"If-Match": str(t["version"])})

            access = api_req(ctx, "GET", f"/api/v1/tournaments/{ipl_tid}/access")
            shared["ipl"]["tid"] = ipl_tid
            shared["ipl"]["viewer_code"] = access["viewerCode"]
            shared["ipl"]["reg_token"] = access["registrationUrl"].rstrip("/").split("/")[-1]

            print(f"[Manager] IPL created ({ipl_tid}), waiting for Player registration...", flush=True)
            ipl_reg_ready.set()
            assert ipl_players_registered.wait(timeout=120), "Timed out waiting for IPL player registration"

            apps = api_req(ctx, "GET", f"/api/v1/tournaments/{ipl_tid}/applicants")
            for ap in apps:
                api_req(ctx, "POST", f"/api/v1/tournaments/{ipl_tid}/applicants/{ap['id']}/verify-payment", {})
                if ap["declaredBatting"] and ap["declaredBowling"]:
                    role = "ALL_ROUNDER"
                elif ap["declaredBatting"]:
                    role = "BATSMAN"
                else:
                    role = "BOWLER"
                api_req(ctx, "POST", f"/api/v1/tournaments/{ipl_tid}/applicants/{ap['id']}/approve", {"role": role})

            cur = api_req(ctx, "POST", f"/api/v1/tournaments/{ipl_tid}/auction/start", {})
            while cur["status"] != "FINISHED":
                if not cur.get("lot"):
                    cur = api_req(ctx, "POST", f"/api/v1/tournaments/{ipl_tid}/auction/next",
                                  {}, {"If-Match": str(cur["version"])})
                    continue
                lot = cur["lot"]
                eligible = [tm for tm in cur["teams"] if not tm.get("blockedCode")]
                buyer = eligible[0]["teamId"]
                bid_res = api_req(ctx, "POST", f"/api/v1/tournaments/{ipl_tid}/auction/lots/{lot['lotId']}/bids",
                                  {"teamId": buyer, "amount": lot["nextValidBid"]},
                                  {"If-Match": str(cur["version"])})
                close_res = api_req(ctx, "POST", f"/api/v1/tournaments/{ipl_tid}/auction/lots/{lot['lotId']}/close",
                                    {}, {"If-Match": str(bid_res["version"])})
                cur = close_res["state"]
                if cur["status"] != "FINISHED":
                    cur = api_req(ctx, "POST", f"/api/v1/tournaments/{ipl_tid}/auction/next",
                                  {}, {"If-Match": str(cur["version"])})

            regen = api_req(ctx, "POST", f"/api/v1/tournaments/{ipl_tid}/fixtures/regenerate", {})
            ipl_venues = [
                "Wankhede Stadium, Mumbai",
                "MA Chidambaram Stadium, Chennai",
                "M. Chinnaswamy Stadium, Bengaluru",
                "Eden Gardens, Kolkata",
            ]
            league_matches = [m for m in regen["matches"] if m["stage"] == "LEAGUE"]
            for idx, m in enumerate(league_matches):
                h_seq, a_seq = score_patterns[idx % len(score_patterns)]
                score_match_api(ctx, ipl_tid, m, h_seq, a_seq, ipl_venues[idx % len(ipl_venues)])
                if idx == 2:
                    ipl_live_ready.set()

            # IPL Playoffs: Q1 & Eliminator -> Q2 -> Final
            for slot in ["Q1", "Eliminator", "Q2", "Final"]:
                pm = next(m for m in get_matches(ctx, ipl_tid) if m["slotLabel"] == slot)
                if slot in ("Q1", "Final"):
                    score_match_api(ctx, ipl_tid, pm, [2, 2, 2, 1, 2, 2], [1, 1, 1, 0, 1, 1], "Wankhede Stadium, Mumbai")
                elif slot == "Eliminator":
                    score_match_api(ctx, ipl_tid, pm, [1, 1, 0, 1, 1, 0], [2, 2, 1, 0, 0, 0], "MA Chidambaram Stadium, Chennai")
                else:
                    score_match_api(ctx, ipl_tid, pm, [2, 2, 1, 2, 1, 1], [1, 0, 1, 1, 0, 1], "Eden Gardens, Kolkata")

            ipl_standings = api_req(ctx, "GET", f"/api/v1/tournaments/{ipl_tid}/standings")
            ipl_leaders = api_req(ctx, "GET", f"/api/v1/tournaments/{ipl_tid}/leaderboards")
            ipl_final_row = next(m for m in get_matches(ctx, ipl_tid) if m["slotLabel"] == "Final")
            shared["ipl"]["standings"] = ipl_standings
            shared["ipl"]["leaderboards"] = ipl_leaders
            shared["ipl"]["final"] = ipl_final_row
            print(f"[Manager] IPL Complete! Champion: {ipl_final_row.get('resultText')}", flush=True)
            ipl_done.set()

            ctx.close()
            browser.close()
    except Exception as e:
        record_error("Manager", repr(e))
        bbl_reg_ready.set()
        bbl_live_ready.set()
        bbl_done.set()
        ipl_reg_ready.set()
        ipl_live_ready.set()
        ipl_done.set()
    finally:
        vids = list(tmp_vid.glob("*.webm"))
        if vids:
            shutil.move(str(vids[0]), str(VIDEOS / "manager_flow.webm"))
        shutil.rmtree(tmp_vid, ignore_errors=True)


def register_players_ui_and_pool(page, ctx, reg_token: str, players: list, take_shot_name: str = None):
    """Register first 2 players through the actual /r/{token} browser UI, and remaining via multipart API."""
    for idx, (pname, phone, bat, bowl) in enumerate(players):
        if idx < 2:
            page.goto(f"{BASE}/r/{reg_token}")
            page.wait_for_selector("#reg-name")
            page.fill("#reg-name", pname)
            page.fill("#reg-phone", phone)
            cbs = page.locator("input[type=checkbox]")
            if bat:
                cbs.nth(0).check()
            if bowl:
                cbs.nth(1).check()
            page.select_option("#reg-size", "L" if idx == 0 else "M")
            if PHOTO.exists():
                page.set_input_files("#reg-photo", str(PHOTO))
            if take_shot_name and idx == 0:
                save_shot(page, take_shot_name)
            for _ in range(6):
                page.click("button[type=submit]")
                page.wait_for_timeout(1200)
                if page.locator("text=✓").count() > 0:
                    break
                if page.locator(".alert.error").count() > 0:
                    print(f"[Player] UI rate limited for {pname}, waiting 15s...", flush=True)
                    time.sleep(15)
            page.wait_for_selector("text=✓")
        else:
            for attempt in range(6):
                res = ctx.request.post(
                    f"{BASE}/api/v1/register/{reg_token}",
                    multipart={
                        "name": pname,
                        "phone": phone,
                        "declaredBatting": "true" if bat else "false",
                        "declaredBowling": "true" if bowl else "false",
                        "submittedBy": "SELF",
                    },
                )
                if res.status == 429:
                    print(f"[Player] Rate limited registering {pname}, waiting 15s...", flush=True)
                    time.sleep(15)
                    continue
                assert res.ok, res.text()
                break


def run_player():
    print("[Player] Starting...", flush=True)
    tmp_vid = VIDEOS / "tmp_player"
    tmp_vid.mkdir(exist_ok=True)
    try:
        with sync_playwright() as p:
            browser = p.chromium.launch()
            ctx = browser.new_context(
                viewport={"width": 430, "height": 900},
                is_mobile=True,
                has_touch=True,
                record_video_dir=str(tmp_vid),
                record_video_size={"width": 430, "height": 900},
            )
            page = ctx.new_page()
            page.on("pageerror", lambda e: record_error("Player", f"pageerror: {e}"))

            # BBL Player Self-Registration
            assert bbl_reg_ready.wait(timeout=120), "Timed out waiting for BBL registration"
            bbl_players = [
                ("Mitchell Marsh", "9810000101", True, True),
                ("Steve Smith", "9810000102", True, False),
                ("Josh Inglis", "9810000103", True, False),
                ("Sean Abbott", "9810000104", False, True),
                ("Glenn Maxwell", "9810000105", True, True),
                ("Marcus Stoinis", "9810000106", True, True),
                ("Usman Khawaja", "9810000107", True, False),
                ("Jhye Richardson", "9810000108", False, True),
            ]
            register_players_ui_and_pool(page, ctx, shared["bbl"]["reg_token"], bbl_players, "02_player_registration.png")
            bbl_players_registered.set()

            # Wait for BBL completion, then verify squad placement, fixtures & stats
            assert bbl_done.wait(timeout=180), "Timed out waiting for BBL completion"
            vc_bbl = shared["bbl"]["viewer_code"]
            page.goto(f"{BASE}/v/{vc_bbl}/squads")
            page.wait_for_selector("text=Perth Scorchers")
            page.goto(f"{BASE}/v/{vc_bbl}/fixtures")
            page.wait_for_selector("text=Final")
            page.goto(f"{BASE}/v/{vc_bbl}/leaderboards")
            page.wait_for_selector("text=Orange Cap")

            # IPL Player Self-Registration
            assert ipl_reg_ready.wait(timeout=120), "Timed out waiting for IPL registration"
            ipl_players = [
                ("Rohit Sharma", "9820000201", True, False),
                ("Jasprit Bumrah", "9820000202", False, True),
                ("MS Dhoni", "9820000203", True, False),
                ("Ravindra Jadeja", "9820000204", True, True),
                ("Virat Kohli", "9820000205", True, False),
                ("Mohammed Siraj", "9820000206", False, True),
                ("Shreyas Iyer", "9820000207", True, False),
                ("Sunil Narine", "9820000208", True, True),
            ]
            register_players_ui_and_pool(page, ctx, shared["ipl"]["reg_token"], ipl_players)
            ipl_players_registered.set()

            assert ipl_done.wait(timeout=180), "Timed out waiting for IPL completion"
            vc_ipl = shared["ipl"]["viewer_code"]
            page.goto(f"{BASE}/v/{vc_ipl}/squads")
            page.wait_for_selector("text=Mumbai Indians")
            page.goto(f"{BASE}/v/{vc_ipl}/fixtures")
            page.wait_for_selector("text=Final")
            page.goto(f"{BASE}/v/{vc_ipl}/leaderboards")
            page.wait_for_selector("text=Orange Cap")

            ctx.close()
            browser.close()
    except Exception as e:
        record_error("Player", repr(e))
        bbl_players_registered.set()
        ipl_players_registered.set()
    finally:
        vids = list(tmp_vid.glob("*.webm"))
        if vids:
            shutil.move(str(vids[0]), str(VIDEOS / "player_flow.webm"))
        shutil.rmtree(tmp_vid, ignore_errors=True)


def run_viewer():
    print("[Viewer] Starting...", flush=True)
    tmp_vid = VIDEOS / "tmp_viewer"
    tmp_vid.mkdir(exist_ok=True)
    try:
        with sync_playwright() as p:
            browser = p.chromium.launch()
            ctx = browser.new_context(
                viewport={"width": 1280, "height": 800},
                record_video_dir=str(tmp_vid),
                record_video_size={"width": 1280, "height": 800},
            )
            page = ctx.new_page()
            page.on("pageerror", lambda e: record_error("Viewer", f"pageerror: {e}"))

            # Wait for BBL live fixtures
            assert bbl_live_ready.wait(timeout=180), "Timed out waiting for BBL live"
            vc_bbl = shared["bbl"]["viewer_code"]
            page.goto(f"{BASE}/v")
            page.wait_for_selector("#vc")
            page.fill("#vc", vc_bbl)
            page.click("button:has-text('Watch')")
            page.wait_for_url(f"**/v/{vc_bbl}")
            page.wait_for_selector(".broadcast-ticker")

            assert bbl_done.wait(timeout=180), "Timed out waiting for BBL done"
            page.goto(f"{BASE}/v/{vc_bbl}/standings")
            page.wait_for_selector("table")
            save_shot(page, "06_bbl_standings_and_final.png")

            page.goto(f"{BASE}/v/{vc_bbl}/fixtures")
            page.wait_for_selector("text=Final")
            bbl_final_id = shared["bbl"]["final"]["id"]
            page.goto(f"{BASE}/v/{vc_bbl}/matches/{bbl_final_id}")
            page.wait_for_selector("text=Official")
            save_shot(page, "07_bbl_final.png")

            # Wait for IPL live & completion
            assert ipl_live_ready.wait(timeout=180), "Timed out waiting for IPL live"
            vc_ipl = shared["ipl"]["viewer_code"]
            page.goto(f"{BASE}/v")
            page.wait_for_selector("#vc")
            page.fill("#vc", vc_ipl)
            page.click("button:has-text('Watch')")
            page.wait_for_url(f"**/v/{vc_ipl}")
            page.wait_for_selector(".broadcast-ticker")

            assert ipl_done.wait(timeout=180), "Timed out waiting for IPL done"
            page.goto(f"{BASE}/v/{vc_ipl}/standings")
            page.wait_for_selector("table")
            save_shot(page, "08_ipl_playoffs_and_standings.png")

            page.goto(f"{BASE}/v/{vc_ipl}/leaderboards")
            page.wait_for_selector("text=Orange Cap")
            save_shot(page, "09_ipl_leaderboards.png")

            ipl_final_id = shared["ipl"]["final"]["id"]
            page.goto(f"{BASE}/v/{vc_ipl}/matches/{ipl_final_id}")
            page.wait_for_selector("text=Official")
            save_shot(page, "10_ipl_final.png")

            ctx.close()
            browser.close()
    except Exception as e:
        record_error("Viewer", repr(e))
    finally:
        vids = list(tmp_vid.glob("*.webm"))
        if vids:
            shutil.move(str(vids[0]), str(VIDEOS / "viewer_flow.webm"))
        shutil.rmtree(tmp_vid, ignore_errors=True)


def main():
    t_mgr = threading.Thread(target=run_manager, name="Manager")
    t_ply = threading.Thread(target=run_player, name="Player")
    t_vwr = threading.Thread(target=run_viewer, name="Viewer")

    t_mgr.start()
    t_ply.start()
    t_vwr.start()

    t_mgr.join()
    t_ply.join()
    t_vwr.join()

    report_path = DEMO / "simulation_results.json"
    report_path.write_text(json.dumps(shared, indent=2), encoding="utf-8")
    print(f"Wrote {report_path}")
    print(f"Screenshots: {len(shared['screenshots'])}, Errors: {len(shared['errors'])}")
    if shared["errors"]:
        print("\n".join(shared["errors"]))
        sys.exit(1)


if __name__ == "__main__":
    main()
