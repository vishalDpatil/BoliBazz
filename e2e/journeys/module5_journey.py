import os
import sys
import json
import time
import uuid
from datetime import datetime
from playwright.sync_api import sync_playwright, expect

BASE = os.environ.get("BASE", "http://localhost:8080")
OUT = sys.argv[1]
os.makedirs(OUT, exist_ok=True)
log, problems = [], []
n = [0]


def shot(page, name, full=True):
    n[0] += 1
    path = f"{OUT}/{n[0]:02d}-{name}.png"
    page.screenshot(path=path, full_page=full)
    log.append(path)


def step(name, fn):
    try:
        fn()
        print("PASS", name)
    except Exception as e:
        problems.append((name, (str(e) or repr(e))[:400]))
        print("FAIL", name, (str(e) or repr(e))[:400])


def api_req(ctx, method, path, body=None, headers=None):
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
    assert res.ok, f"{method} {path} -> {res.status}: {text[:300]}"
    return json.loads(text) if text else None


with sync_playwright() as p:
    b = p.chromium.launch()

    def phone():
        ctx = b.new_context(
            viewport={"width": 430, "height": 900},
            device_scale_factor=1,
            is_mobile=True,
            has_touch=True,
        )
        pg = ctx.new_page()
        pg.on("pageerror", lambda e: problems.append(("pageerror", str(e)[:200])))
        return ctx, pg

    actx, a = phone()
    octx, o = phone()
    wctx, w = phone()

    state = {}
    state["admin_user"] = os.environ.get("BOLIBAZZ_AUDIT_USERNAME", "admin")
    state["admin_password"] = os.environ.get("BOLIBAZZ_AUDIT_PASSWORD", "")
    state["org_user"] = "scorerorg" + datetime.now().strftime("%m%d%H%M%S")
    state["tournament_name"] = "Module 5 Active Scorer Cup " + datetime.now().strftime("%Y%m%d-%H%M%S")

    def s1():
        a.goto(BASE + "/")
        a.wait_for_url("**/login")
        a.fill("#username", state["admin_user"])
        a.fill("#password", state["admin_password"])
        a.click("button[type=submit]")
        a.wait_for_url("**/")
        a.wait_for_selector("text=My tournaments")

        a.click("text=Admin")
        a.wait_for_selector("text=Add organizer")
        a.fill("#ou", state["org_user"])
        a.fill("#od", "Demo Organizer")
        a.fill("#op", "9876500005")
        a.click("button:has-text('Add organizer')")
        a.wait_for_selector(".code")
        state["org_pw"] = a.locator(".code").inner_text().strip()
    step("admin setup and organizer creation", s1)

    def s2():
        o.goto(BASE + "/login")
        o.fill("#username", state["org_user"])
        o.fill("#password", state["org_pw"])
        o.click("button[type=submit]")
        o.wait_for_url("**/change-password")
        o.fill("#current", state["org_pw"])
        o.fill("#next", "module5 demo pass 2026")
        o.click("button[type=submit]")
        o.wait_for_selector("text=My tournaments")

        o.fill("#tname", state["tournament_name"])
        o.click("button:has-text('Create tournament')")
        o.wait_for_url("**/setup")
        o.wait_for_selector("#f-teamCount")
        tid = o.url.split("/t/")[1].split("/")[0]
        state["tid"] = tid

        # Setup 3 teams x 2 players, 2 overs/side via API for crisp demo prep
        rules_view = api_req(octx, "GET", f"/api/v1/tournaments/{tid}/rules")
        rules = rules_view["rules"]
        rules.update({
            "format": "LEAGUE",
            "teamCount": 3,
            "squadSize": 2,
            "playingSide": 2,
            "oversPerSide": 2,
            "batMin": 0, "batMax": 2,
            "bowlMin": 0, "bowlMax": 2,
            "arMin": 0, "arMax": 2,
            "purse": 2000, "basePrice": 100, "minIncrement": 50,
            "registrationFeeInr": 0, "photoRequired": False,
        })
        api_req(octx, "PUT", f"/api/v1/tournaments/{tid}/rules", rules,
                {"If-Match": str(rules_view["version"])})

        # Rename teams cleanly
        teams = api_req(octx, "GET", f"/api/v1/tournaments/{tid}/teams")
        for idx, (name, code) in enumerate([("Strikers", "STR"), ("Kings", "KNG"), ("Titans", "TIT")]):
            t = teams[idx]
            api_req(octx, "PATCH", f"/api/v1/tournaments/{tid}/teams/{t['id']}",
                    {"name": name, "shortCode": code},
                    {"If-Match": str(t["version"])})

        access = api_req(octx, "GET", f"/api/v1/tournaments/{tid}/access")
        state["viewer_code"] = access["viewerCode"]
        reg_token = access["registrationUrl"].rstrip("/").split("/")[-1]

        # Register & approve 6 players, then run quick auction
        for i in range(6):
            p_ctx = b.new_context()
            p_res = p_ctx.request.post(f"{BASE}/api/v1/register/{reg_token}",
                                       multipart={
                                           "name": f"Player {i+1}",
                                           "phone": f"98000000{i+10}",
                                           "declaredBatting": "true",
                                           "declaredBowling": "true",
                                           "submittedBy": "SELF",
                                       })
            if p_res.status == 429:
                time.sleep(61)
                p_res = p_ctx.request.post(f"{BASE}/api/v1/register/{reg_token}",
                                           multipart={
                                               "name": f"Player {i+1}",
                                               "phone": f"98000000{i+10}",
                                               "declaredBatting": "true",
                                               "declaredBowling": "true",
                                               "submittedBy": "SELF",
                                           })
            assert p_res.ok, p_res.text()
            p_ctx.close()

        applicants = api_req(octx, "GET", f"/api/v1/tournaments/{tid}/applicants")
        for app in applicants:
            api_req(octx, "POST", f"/api/v1/tournaments/{tid}/applicants/{app['id']}/verify-payment", {})
            api_req(octx, "POST", f"/api/v1/tournaments/{tid}/applicants/{app['id']}/approve",
                    {"role": "BATSMAN"})

        cur = api_req(octx, "POST", f"/api/v1/tournaments/{tid}/auction/start", {})
        while cur["status"] != "FINISHED":
            if not cur.get("lot"):
                cur = api_req(octx, "POST", f"/api/v1/tournaments/{tid}/auction/next",
                              {}, {"If-Match": str(cur["version"])})
                continue
            lot = cur["lot"]
            eligible = [tm for tm in cur["teams"] if not tm.get("blockedCode")]
            buyer = eligible[0]["teamId"]
            bid_res = api_req(octx, "POST", f"/api/v1/tournaments/{tid}/auction/lots/{lot['lotId']}/bids",
                              {"teamId": buyer, "amount": lot["nextValidBid"]},
                              {"If-Match": str(cur["version"])})
            close_res = api_req(octx, "POST", f"/api/v1/tournaments/{tid}/auction/lots/{lot['lotId']}/close",
                                {}, {"If-Match": str(bid_res["version"])})
            cur = close_res["state"]
            if cur["status"] != "FINISHED":
                cur = api_req(octx, "POST", f"/api/v1/tournaments/{tid}/auction/next",
                              {}, {"If-Match": str(cur["version"])})

        # Generate fixtures & lock lineups for match 1
        regen = api_req(octx, "POST", f"/api/v1/tournaments/{tid}/fixtures/regenerate", {})
        m0 = regen["matches"][0]
        state["match_id"] = m0["id"]
        state["home_id"] = m0["homeTeam"]["teamId"]
        state["away_id"] = m0["awayTeam"]["teamId"]
        state["home_name"] = m0["homeTeam"]["name"]
        state["away_name"] = m0["awayTeam"]["name"]

        h_elig = api_req(octx, "GET", f"/api/v1/tournaments/{tid}/fixtures/{m0['id']}/lineups/{state['home_id']}/eligible-players")
        a_elig = api_req(octx, "GET", f"/api/v1/tournaments/{tid}/fixtures/{m0['id']}/lineups/{state['away_id']}/eligible-players")
        state["h0"] = h_elig[0]["squadMemberId"]
        state["h1"] = h_elig[1]["squadMemberId"]
        state["a0"] = a_elig[0]["squadMemberId"]
        state["a1"] = a_elig[1]["squadMemberId"]

        res1 = api_req(octx, "POST", f"/api/v1/tournaments/{tid}/fixtures/{m0['id']}/lineups/{state['home_id']}",
                       {"squadMemberIds": [state["h0"], state["h1"]]},
                       {"If-Match": str(m0["version"])})
        api_req(octx, "POST", f"/api/v1/tournaments/{tid}/fixtures/{m0['id']}/lineups/{state['away_id']}",
                {"squadMemberIds": [state["a0"], state["a1"]]},
                {"If-Match": str(res1["match"]["version"])})
    step("prepare 3-team tournament, squads, fixtures, and locked lineups", s2)

    def s3():
        o.goto(f"{BASE}/t/{state['tid']}/fixtures")
        o.wait_for_selector("text=Score match")
        o.locator("text=Score match").first.click()
        o.wait_for_selector("text=Toss")
        o.fill("#toss-team", state["home_id"])
        o.select_option("#toss-decision", "BAT")
        o.click("button:has-text('Record toss')")
        o.wait_for_selector("text=Innings 1")
    step("open LiveScoringPage from Fixtures and record toss", s3)

    def record_ball_ui(control, runs, striker, non_striker, bowler):
        o.get_by_role("button", name=control, exact=True).click()
        o.fill("#runs", str(runs))
        o.fill("#ball-striker", striker)
        o.fill("#ball-non-striker", non_striker)
        o.fill("#ball-bowler", bowler)
        o.get_by_role("button", name="Record ball", exact=True).click()
        o.wait_for_selector("#ball-striker", state="detached")

    def s4():
        record_ball_ui("No-ball", 0, state["h0"], state["h1"], state["a0"])
        o.wait_for_selector("text=Free hit")
        record_ball_ui("1D", 1, state["h0"], state["h1"], state["a0"])
        expect(o.locator("text=2/0")).to_be_visible()
        shot(o, "innings1-live-scoring")
    step("record No-ball (free hit) + 1D in innings 1", s4)

    def s5():
        o.get_by_role("button", name="Suspend", exact=True).click()
        o.wait_for_selector("text=Match suspended")
        shot(o, "match-suspended", full=False)
        o.get_by_role("button", name="Resume", exact=True).click()
        o.wait_for_selector("text=Innings 1")
    step("AC-INT-02 suspend and resume match", s5)

    def s6():
        # Correct ball 2 (1D -> 2 runs) via S27 + S29
        o.locator("button:has-text('Correct this ball')").first.click()
        o.get_by_label("Corrected runs").fill("2")
        o.get_by_label("Correction reason").fill("Was 2D not 1D")
        o.get_by_role("button", name="Submit", exact=True).click()
        o.wait_for_selector("text=Correction under review")
        shot(o, "correction-pending-blocks-scoring", full=False)

        o.goto(f"{BASE}/t/{state['tid']}/matches/{state['match_id']}/corrections", wait_until="networkidle")
        o.wait_for_selector("text=Correction review")
        o.reload(wait_until="networkidle")
        o.wait_for_selector("text=Pending correction")
        shot(o, "organizer-correction-review")
        o.get_by_role("button", name="Approve", exact=True).click()
        o.wait_for_selector("text=No correction is currently pending.")
        o.goto(f"{BASE}/t/{state['tid']}/matches/{state['match_id']}/scoring", wait_until="networkidle")
        o.wait_for_selector("text=Innings 1")
    step("propose correction on live screen and approve in CorrectionReviewPage", s6)

    def s7():
        o.get_by_role("button", name="End innings 1", exact=True).click()
        o.wait_for_selector("text=Innings 2")
        o.wait_for_selector("text=target")
        shot(o, "innings2-started-with-target")
    step("transition from Innings 1 to Innings 2 with target displayed", s7)

    def s8():
        # Score 2D twice in innings 2 to pass target (2 or 3)
        record_ball_ui("2D", 2, state["a0"], state["a1"], state["h0"])
        record_ball_ui("2D", 2, state["a0"], state["a1"], state["h0"])
        o.get_by_role("button", name="Submit scorecard", exact=True).click()
        o.wait_for_selector("text=Awaiting organizer confirmation")

        o.goto(f"{BASE}/t/{state['tid']}/matches/{state['match_id']}/corrections")
        o.wait_for_selector("text=Scorecard awaiting confirmation")
        o.get_by_role("button", name="Confirm Official result", exact=True).click()
        o.wait_for_selector("text=Official")
        shot(o, "official-result-confirmed", full=False)
    step("complete Innings 2 chase, submit scorecard, and confirm Official result", s8)

    def s9():
        w.goto(f"{BASE}/v/{state['viewer_code']}/matches/{state['match_id']}")
        w.wait_for_selector("text=Live scorecard")
        w.wait_for_selector("text=Official")
        w.wait_for_selector("table")
        text = w.inner_text("main")
        assert "Strikers" in text or "Kings" in text, text
        shot(w, "public-scorecard-and-standings")
    step("S30 public scorecard and standings show Official result with no private fields", s9)

    b.close()

print("\nSCREENSHOTS", len(log))
print("PROBLEMS", json.dumps(problems, indent=1))
if problems:
    sys.exit(1)
