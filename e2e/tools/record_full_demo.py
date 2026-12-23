"""Record a complete end-to-end BoliBazz demo video (Organizer + Scorer + Viewer).

Produces:
  - e2e/artifacts/bolibazz-full-demo.webm   (1280x720 continuous HD video)
  - e2e/artifacts/demo_shots/*.png          (key frame snapshots)

Usage:
  Start BoliBazz locally on http://localhost:8080, then run:
      python e2e/tools/record_full_demo.py

Optional env vars:
  BASE                      (default http://localhost:8080)
  BOLIBAZZ_ADMIN_USERNAME   (default admin)
  BOLIBAZZ_ADMIN_PASSWORD   (default change-me-first)
  BOLIBAZZ_NEW_PASSWORD     (default DemoAdmin!2026 — used only if mustChangePassword is true)
"""
import json
import os
import shutil
import time
import uuid
from pathlib import Path
from playwright.sync_api import sync_playwright

BASE = os.environ.get("BASE", "http://localhost:8080").rstrip("/")
ADMIN_USER = os.environ.get("BOLIBAZZ_ADMIN_USERNAME", "admin")
ADMIN_INIT_PASS = os.environ.get("BOLIBAZZ_ADMIN_PASSWORD", "change-me-first")
ADMIN_NEW_PASS = os.environ.get("BOLIBAZZ_NEW_PASSWORD", "turf-floodlights-over-nine-42")
SCORER_USER = "scorer_" + time.strftime("%H%M%S")
SCORER_PASS = "boundary-rope-evening-match-88"

ROOT = Path(__file__).resolve().parent.parent
ARTIFACTS = ROOT / "artifacts"
RAW_DIR = ARTIFACTS / "raw_demo"
SHOTS_DIR = ARTIFACTS / "demo_shots"
OUT_VIDEO = ARTIFACTS / "bolibazz-full-demo.webm"

ARTIFACTS.mkdir(parents=True, exist_ok=True)
if RAW_DIR.exists():
    shutil.rmtree(RAW_DIR)
RAW_DIR.mkdir(parents=True, exist_ok=True)
if SHOTS_DIR.exists():
    shutil.rmtree(SHOTS_DIR)
SHOTS_DIR.mkdir(parents=True, exist_ok=True)


def log(msg: str):
    print(f"[DEMO] {msg}", flush=True)


def wait_for_server(timeout_s: int = 180):
    import urllib.request
    import urllib.error
    deadline = time.time() + timeout_s
    while time.time() < deadline:
        try:
            with urllib.request.urlopen(BASE + "/actuator/health", timeout=5) as r:
                if r.status == 200:
                    log(f"Server ready at {BASE}")
                    return
        except Exception:
            pass
        try:
            with urllib.request.urlopen(BASE + "/", timeout=5) as r:
                if r.status < 500:
                    log(f"Server ready at {BASE}")
                    return
        except Exception:
            pass
        time.sleep(2)
    raise RuntimeError(f"Server at {BASE} did not become ready in {timeout_s}s")


def _get_req_client(ctx):
    return ctx.request if hasattr(ctx, "request") else ctx


def _get_cookies(ctx):
    if hasattr(ctx, "cookies"):
        return ctx.cookies()
    return ctx.storage_state().get("cookies", [])


def api_req(ctx, method: str, path: str, body=None, headers=None, multipart=None):
    xsrf = ""
    for c in _get_cookies(ctx):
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
    if multipart is not None:
        opts["multipart"] = multipart
    elif body is not None:
        opts["data"] = body
    res = _get_req_client(ctx).fetch(BASE + path, method=method, **opts)
    text = res.text()
    if not res.ok:
        raise RuntimeError(f"{method} {path} -> {res.status}: {text[:500]}")
    return json.loads(text) if text else None


def show_chapter_card(page, eyebrow: str, title: str, subtitle: str, accent: str = "#f59e0b", hold_ms: int = 2400):
    """Display a sleek full-screen broadcast chapter card overlay inside the page."""
    page.evaluate(
        """({eyebrow, title, subtitle, accent}) => {
            const old = document.getElementById('__demo_card__');
            if (old) old.remove();
            const cap = document.getElementById('__demo_caption__');
            if (cap) cap.remove();
            const el = document.createElement('div');
            el.id = '__demo_card__';
            el.style.cssText = [
                'position:fixed', 'inset:0', 'z-index:2147483647',
                'display:flex', 'flex-direction:column', 'align-items:center', 'justify-content:center',
                'background:radial-gradient(circle at 20% 20%, #1e293b 0%, #090f1d 65%, #04070f 100%)',
                'color:#f8fafc', 'font-family:Inter,system-ui,-apple-system,Segoe UI,sans-serif',
                'text-align:center', 'padding:48px', 'opacity:0', 'transition:opacity 0.35s ease'
            ].join(';');
            el.innerHTML = `
                <div style="display:inline-flex;align-items:center;gap:10px;padding:6px 16px;border-radius:999px;border:1px solid ${accent}66;background:${accent}1f;color:${accent};font-size:13px;font-weight:700;letter-spacing:0.14em;text-transform:uppercase;margin-bottom:22px;">
                    <span style="width:8px;height:8px;border-radius:50%;background:${accent};display:inline-block;"></span>
                    ${eyebrow}
                </div>
                <div style="font-size:52px;font-weight:800;letter-spacing:-0.025em;line-height:1.1;max-width:900px;margin-bottom:18px;">
                    ${title}
                </div>
                <div style="font-size:21px;color:#cbd5e1;max-width:740px;line-height:1.45;font-weight:400;">
                    ${subtitle}
                </div>
                <div style="margin-top:34px;width:96px;height:4px;border-radius:999px;background:linear-gradient(90deg, ${accent}, #38bdf8);"></div>
            `;
            document.body.appendChild(el);
            requestAnimationFrame(() => { el.style.opacity = '1'; });
        }""",
        {"eyebrow": eyebrow, "title": title, "subtitle": subtitle, "accent": accent},
    )
    page.wait_for_timeout(hold_ms)
    page.evaluate(
        """() => {
            const el = document.getElementById('__demo_card__');
            if (el) {
                el.style.opacity = '0';
                setTimeout(() => el.remove(), 350);
            }
        }"""
    )
    page.wait_for_timeout(380)


def set_caption(page, role: str, text: str, accent: str = "#f59e0b"):
    """Show a compact narrator pill at the bottom of the screen."""
    page.evaluate(
        """({role, text, accent}) => {
            let el = document.getElementById('__demo_caption__');
            if (!el) {
                el = document.createElement('div');
                el.id = '__demo_caption__';
                el.style.cssText = [
                    'position:fixed', 'left:50%', 'bottom:18px', 'transform:translateX(-50%)',
                    'z-index:2147483646', 'pointer-events:none',
                    'display:flex', 'align-items:center', 'gap:12px',
                    'padding:10px 20px', 'border-radius:999px',
                    'background:rgba(9,15,29,0.88)', 'backdrop-filter:blur(10px)',
                    'border:1px solid rgba(255,255,255,0.14)',
                    'box-shadow:0 12px 32px rgba(0,0,0,0.45)',
                    'color:#f8fafc', 'font-family:Inter,system-ui,-apple-system,Segoe UI,sans-serif',
                    'font-size:14px', 'font-weight:500', 'white-space:nowrap', 'max-width:92vw'
                ].join(';');
                document.body.appendChild(el);
            }
            el.innerHTML = `<span style="background:${accent};color:#090f1d;font-size:11px;font-weight:800;letter-spacing:0.1em;text-transform:uppercase;padding:3px 9px;border-radius:999px;">${role}</span><span>${text}</span>`;
        }""",
        {"role": role, "text": text, "accent": accent},
    )


def clear_caption(page):
    page.evaluate("() => { const el = document.getElementById('__demo_caption__'); if (el) el.remove(); }")


def smooth_scroll(page, y_target: int, steps: int = 8, pause_ms: int = 90):
    cur = page.evaluate("() => window.scrollY")
    delta = (y_target - cur) / max(steps, 1)
    for i in range(1, steps + 1):
        page.evaluate(f"() => window.scrollTo(0, {int(cur + delta * i)})")
        page.wait_for_timeout(pause_ms)


def save_shot(page, name: str):
    page.screenshot(path=str(SHOTS_DIR / f"{name}.png"), full_page=False)
    log(f"Captured snapshot: {name}.png")


def login_admin_api(ctx):
    _get_req_client(ctx).get(BASE + "/api/v1/auth/me")
    # Try initial password first, fall back to new password if already changed
    last_err = None
    for pwd in (ADMIN_INIT_PASS, ADMIN_NEW_PASS):
        try:
            res = api_req(ctx, "POST", "/api/v1/auth/login", {"username": ADMIN_USER, "password": pwd})
            if res.get("mustChangePassword"):
                api_req(ctx, "POST", "/api/v1/auth/change-password", {
                    "currentPassword": pwd,
                    "newPassword": ADMIN_NEW_PASS,
                })
                return ADMIN_NEW_PASS
            return pwd
        except Exception as e:
            last_err = e
            log(f"Login attempt failed: {e}")
            continue
    raise RuntimeError(f"Could not log in as admin with initial or demo password: {last_err}")


def prepare_tournament(p):
    """Seed tournament, rules, teams, scorer login, and 6 registered players BEFORE recording."""
    log("Phase 1: Preparing tournament data via API (no dead air in video)...")
    ctx = p.request.new_context()
    admin_pwd = login_admin_api(ctx)

    t_name = "BoliBazz Premier Cup 2026"
    tournament = api_req(ctx, "POST", "/api/v1/tournaments", {"name": t_name})
    tid = tournament["id"]
    log(f"Created tournament: {t_name} ({tid})")

    rules_view = api_req(ctx, "GET", f"/api/v1/tournaments/{tid}/rules")
    rules = dict(rules_view["rules"])
    rules.update({
        "format": "LEAGUE",
        "teamCount": 3,
        "squadSize": 2,
        "playingSide": 2,
        "oversPerSide": 2,
        "batMin": 0,
        "batMax": 2,
        "bowlMin": 0,
        "bowlMax": 2,
        "arMin": 0,
        "arMax": 2,
        "purse": 2000,
        "basePrice": 100,
        "minIncrement": 50,
        "registrationFeeInr": 0,
        "photoRequired": False,
    })
    api_req(ctx, "PUT", f"/api/v1/tournaments/{tid}/rules", rules,
            {"If-Match": str(rules_view["version"])})

    teams = api_req(ctx, "GET", f"/api/v1/tournaments/{tid}/teams")
    team_names = [
        ("Royal Strikers", "STR"),
        ("Mumbai Kings", "KNG"),
        ("Titans XI", "TIT"),
    ]
    for team, (name, code) in zip(teams, team_names):
        api_req(ctx, "PATCH", f"/api/v1/tournaments/{tid}/teams/{team['id']}",
                {"name": name, "shortCode": code}, {"If-Match": str(team["version"])})

    # Create scorer login for Act 2 via /access/scorer (returns generated username + temp password)
    scorer_creds = api_req(ctx, "POST", f"/api/v1/tournaments/{tid}/access/scorer", {})
    scorer_user = scorer_creds["username"]
    scorer_temp_pwd = scorer_creds["temporaryPassword"]
    # Complete first-login password change in prep so Act 2 lands straight on Scorer Home
    s_ctx = p.request.new_context()
    _get_req_client(s_ctx).get(BASE + "/api/v1/auth/me")
    api_req(s_ctx, "POST", "/api/v1/auth/scorer/login", {
        "username": scorer_user,
        "password": scorer_temp_pwd,
    })
    api_req(s_ctx, "POST", "/api/v1/auth/change-password", {
        "currentPassword": scorer_temp_pwd,
        "newPassword": SCORER_PASS,
    })
    s_ctx.dispose()

    access = api_req(ctx, "GET", f"/api/v1/tournaments/{tid}/access")
    viewer_code = access["viewerCode"]
    reg_token = access["registrationUrl"].rstrip("/").split("/")[-1]
    log(f"Viewer code: {viewer_code} | Scorer: {scorer_user}")

    # Register 6 players (rate limit is per client address; wait once if 429)
    players = [
        ("Aarav Sharma", "9820010001", True, False, "M"),
        ("Rohan Verma", "9820010002", True, True, "L"),
        ("Vikram Patel", "9820010003", False, True, "M"),
        ("Kabir Mehta", "9820010004", True, False, "XL"),
        ("Devansh Nair", "9820010005", True, True, "M"),
        ("Siddharth Rao", "9820010006", False, True, "L"),
    ]
    for idx, (pname, phone, bat, bowl, size) in enumerate(players, start=1):
        while True:
            anon = p.request.new_context()
            anon.get(BASE + "/api/v1/auth/me")
            res = anon.post(
                BASE + f"/api/v1/register/{reg_token}",
                multipart={
                    "name": pname,
                    "phone": phone,
                    "declaredBatting": "true" if bat else "false",
                    "declaredBowling": "true" if bowl else "false",
                    "submittedBy": "SELF",
                    "jerseySize": size,
                },
            )
            status = res.status
            body = res.text()
            anon.dispose()
            if status == 429:
                log(f"Rate limit hit before player {idx}/6; waiting 61s in prep phase...")
                time.sleep(61)
                continue
            if status >= 400:
                raise RuntimeError(f"Register player {pname} failed ({status}): {body[:300]}")
            log(f"Registered player {idx}/6: {pname}")
            break

    # Verify payments for all 6; keep 2 unapproved so organizer approves them LIVE on camera
    def role_for(a):
        bat = bool(a.get("declaredBatting"))
        bowl = bool(a.get("declaredBowling"))
        if bat and bowl:
            return "ALL_ROUNDER"
        if bowl:
            return "BOWLER"
        return "BATSMAN"

    applicants = api_req(ctx, "GET", f"/api/v1/tournaments/{tid}/applicants")
    for idx, app in enumerate(applicants):
        api_req(ctx, "POST", f"/api/v1/tournaments/{tid}/applicants/{app['id']}/verify-payment", {})
        if idx < len(applicants) - 2:
            api_req(ctx, "POST", f"/api/v1/tournaments/{tid}/applicants/{app['id']}/approve",
                    {"role": role_for(app)})

    ctx.dispose()
    return {
        "tid": tid,
        "name": t_name,
        "admin_pwd": admin_pwd,
        "scorer_user": scorer_user,
        "viewer_code": viewer_code,
        "viewer_code_clean": viewer_code.replace(" ", "").replace("-", "").upper(),
    }


def record_demo(p, info: dict):
    log("Phase 2: Starting 1280x720 video recording...")
    browser = p.chromium.launch(headless=True)
    context = browser.new_context(
        viewport={"width": 1280, "height": 720},
        record_video_dir=str(RAW_DIR),
        record_video_size={"width": 1280, "height": 720},
    )
    page = context.new_page()
    tid = info["tid"]
    vc = info["viewer_code"]
    vc_clean = info["viewer_code_clean"]
    admin_pwd = info["admin_pwd"]

    # Helper to call API using the browser context (shares session cookies)
    def browser_api(method, path, body=None, headers=None):
        return api_req(context, method, path, body=body, headers=headers)

    # Start on blank origin to avoid flash
    page.goto(BASE + "/login", wait_until="networkidle")

    # ================================================================
    # INTRO CARD
    # ================================================================
    show_chapter_card(
        page,
        "BoliBazz · Full Product Demo",
        "One Platform for Box-Cricket Tournaments",
        "Walk through every live role: Organizer setup & auction, Scorer ball-by-ball console, and public Viewer broadcast portal.",
        accent="#f59e0b",
        hold_ms=3000,
    )

    # ================================================================
    # ACT 1: ORGANIZER
    # ================================================================
    show_chapter_card(
        page,
        "Act 1 of 3 · Organizer",
        "Setup, Teams, Auction & Fixtures",
        "Configure tournament rules with live impact preview, approve players, run the live bidding room, and generate fixtures.",
        accent="#38bdf8",
        hold_ms=2400,
    )

    set_caption(page, "ORGANIZER", "Signing in to the Organizer Console", "#38bdf8")
    page.fill("#username", ADMIN_USER)
    page.wait_for_timeout(350)
    page.fill("#password", admin_pwd)
    page.wait_for_timeout(350)
    page.click('button[type="submit"]')
    page.wait_for_url(BASE + "/", timeout=15000)
    page.wait_for_load_state("networkidle")
    set_caption(page, "ORGANIZER", "Tournament Dashboard — BoliBazz Premier Cup 2026", "#38bdf8")
    page.wait_for_timeout(1800)
    save_shot(page, "01_organizer_dashboard")

    # Setup Page
    page.goto(f"{BASE}/t/{tid}/setup", wait_until="networkidle")
    set_caption(page, "ORGANIZER", "Setup & Rules — Live impact preview validates purse, squad size & overs", "#38bdf8")
    page.wait_for_timeout(1600)
    smooth_scroll(page, 420)
    page.wait_for_timeout(1200)
    smooth_scroll(page, 0)
    page.wait_for_timeout(700)
    save_shot(page, "02_organizer_setup")

    # Teams Page
    page.goto(f"{BASE}/t/{tid}/teams", wait_until="networkidle")
    set_caption(page, "ORGANIZER", "Teams & Short Codes — Royal Strikers, Mumbai Kings & Titans XI", "#38bdf8")
    page.wait_for_timeout(2000)
    save_shot(page, "03_organizer_teams")

    # Access Page
    page.goto(f"{BASE}/t/{tid}/access", wait_until="networkidle")
    set_caption(page, "ORGANIZER", f"Access — Viewer Code ({vc}), Registration Link & Scorer Login", "#38bdf8")
    page.wait_for_timeout(2200)
    save_shot(page, "04_organizer_access")

    # Applicants Page — approve remaining pending players live on camera
    page.goto(f"{BASE}/t/{tid}/applicants", wait_until="networkidle")
    set_caption(page, "ORGANIZER", "Applicants — Fee verified; approving final players for the auction pool", "#38bdf8")
    page.wait_for_timeout(1600)
    save_shot(page, "05_organizer_applicants")

    # Approve any remaining unapproved players via API with matching declared role
    applicants = browser_api("GET", f"/api/v1/tournaments/{tid}/applicants")
    for app in applicants:
        if app.get("status") not in ("APPROVED", "IN_AUCTION", "SOLD"):
            bat = bool(app.get("declaredBatting"))
            bowl = bool(app.get("declaredBowling"))
            role = "ALL_ROUNDER" if (bat and bowl) else ("BOWLER" if bowl else "BATSMAN")
            browser_api("POST", f"/api/v1/tournaments/{tid}/applicants/{app['id']}/approve",
                        {"role": role})
    page.reload(wait_until="networkidle")
    set_caption(page, "ORGANIZER", "All 6 players approved and ready for live auction!", "#38bdf8")
    page.wait_for_timeout(1600)

    # Auction Control Page — run live auction visibly!
    page.goto(f"{BASE}/t/{tid}/auction", wait_until="networkidle")
    set_caption(page, "ORGANIZER", "Live Auction Control Room — Starting the bidding session", "#38bdf8")
    page.wait_for_timeout(1500)
    start_btn = page.get_by_role("button", name="Start auction")
    if start_btn.count() > 0:
        start_btn.first.click()
        page.wait_for_timeout(1500)
    save_shot(page, "06_organizer_auction_live")

    # Perform 1 full dramatic lot bidding sequence on UI/API so viewers see live bids & sold state
    auc_state = browser_api("GET", f"/api/v1/tournaments/{tid}/auction")
    if not auc_state.get("lot"):
        try:
            auc_state = browser_api("POST", f"/api/v1/tournaments/{tid}/auction/next", {},
                                    {"If-Match": str(auc_state["version"])})
        except Exception:
            auc_state = browser_api("GET", f"/api/v1/tournaments/{tid}/auction")
    page.reload(wait_until="networkidle")
    set_caption(page, "ORGANIZER", "First player on the block — Teams placing live bids", "#38bdf8")
    page.wait_for_timeout(1600)

    for b_idx in range(3):
        lot = auc_state.get("lot")
        if not lot:
            break
        eligible = [t for t in auc_state["teams"] if not t.get("blockedCode")]
        buyer = eligible[b_idx % len(eligible)]["teamId"]
        buyer_name = eligible[b_idx % len(eligible)]["name"]
        bid_amt = lot["nextValidBid"]
        set_caption(page, "ORGANIZER", f"BID ₹{bid_amt} by {buyer_name}!", "#f59e0b")
        auc_state = browser_api("POST", f"/api/v1/tournaments/{tid}/auction/lots/{lot['lotId']}/bids",
                                {"teamId": buyer, "amount": bid_amt},
                                {"If-Match": str(auc_state["version"])})
        page.reload(wait_until="networkidle")
        page.wait_for_timeout(1200)

    save_shot(page, "07_organizer_auction_bidding")
    if auc_state.get("lot"):
        lot = auc_state["lot"]
        closed = browser_api("POST", f"/api/v1/tournaments/{tid}/auction/lots/{lot['lotId']}/close", {},
                             {"If-Match": str(auc_state["version"])})
        auc_state = closed["state"]
        set_caption(page, "ORGANIZER", "SOLD! Player assigned and purse deducted automatically", "#22c55e")
        page.reload(wait_until="networkidle")
        page.wait_for_timeout(1500)

    # Complete remaining auction lots quickly
    while auc_state["status"] != "FINISHED":
        if not auc_state.get("lot"):
            auc_state = browser_api("POST", f"/api/v1/tournaments/{tid}/auction/next", {},
                                    {"If-Match": str(auc_state["version"])})
            continue
        lot = auc_state["lot"]
        eligible = [t for t in auc_state["teams"] if not t.get("blockedCode")]
        buyer = eligible[0]["teamId"]
        bid = browser_api("POST", f"/api/v1/tournaments/{tid}/auction/lots/{lot['lotId']}/bids",
                          {"teamId": buyer, "amount": lot["nextValidBid"]},
                          {"If-Match": str(auc_state["version"])})
        closed = browser_api("POST", f"/api/v1/tournaments/{tid}/auction/lots/{lot['lotId']}/close", {},
                             {"If-Match": str(bid["version"])})
        auc_state = closed["state"]

    # Squads Page
    page.goto(f"{BASE}/t/{tid}/squads", wait_until="networkidle")
    set_caption(page, "ORGANIZER", "Auction Complete — Balanced squads & remaining purses", "#38bdf8")
    page.wait_for_timeout(2100)
    save_shot(page, "08_organizer_squads")

    # Fixtures Page — generate fixtures & lock Match 1 lineups
    regen = browser_api("POST", f"/api/v1/tournaments/{tid}/fixtures/regenerate", {})
    matches = regen["matches"]
    m1 = matches[0]
    m1_id = m1["id"]
    home_id = m1["homeTeam"]["teamId"]
    away_id = m1["awayTeam"]["teamId"]
    h_name = m1["homeTeam"]["name"]
    a_name = m1["awayTeam"]["name"]

    # Set venue on Match 1 and confirm lineups
    browser_api("PATCH", f"/api/v1/tournaments/{tid}/fixtures/{m1_id}",
                {"venue": "Box Arena · Turf 1"}, {"If-Match": str(m1["version"])})
    fx_res = browser_api("GET", f"/api/v1/tournaments/{tid}/fixtures")
    fx_list = fx_res["matches"] if isinstance(fx_res, dict) else fx_res
    m1_fresh = next(m for m in fx_list if m["id"] == m1_id)
    cur_ver = m1_fresh["version"]
    home_elig = browser_api("GET", f"/api/v1/tournaments/{tid}/fixtures/{m1_id}/lineups/{home_id}/eligible-players")
    away_elig = browser_api("GET", f"/api/v1/tournaments/{tid}/fixtures/{m1_id}/lineups/{away_id}/eligible-players")
    r_lineup = browser_api("POST", f"/api/v1/tournaments/{tid}/fixtures/{m1_id}/lineups/{home_id}",
                           {"squadMemberIds": [home_elig[0]["squadMemberId"], home_elig[1]["squadMemberId"]]},
                           {"If-Match": str(cur_ver)})
    browser_api("POST", f"/api/v1/tournaments/{tid}/fixtures/{m1_id}/lineups/{away_id}",
                {"squadMemberIds": [away_elig[0]["squadMemberId"], away_elig[1]["squadMemberId"]]},
                {"If-Match": str(r_lineup["match"]["version"])})

    page.goto(f"{BASE}/t/{tid}/fixtures", wait_until="networkidle")
    set_caption(page, "ORGANIZER", f"Fixtures & Lineups — Opening clash: {h_name} vs {a_name}", "#38bdf8")
    page.wait_for_timeout(2200)
    save_shot(page, "09_organizer_fixtures")

    # Log out Organizer cleanly
    browser_api("POST", "/api/v1/auth/logout", {})

    # ================================================================
    # ACT 2: SCORER
    # ================================================================
    page.goto(BASE + "/login", wait_until="networkidle")
    show_chapter_card(
        page,
        "Act 2 of 3 · Scorer",
        "Fast, Touch-Ready Live Scoring",
        "Dedicated scorer login with isolated access: record the toss, choose openers, and score every delivery ball-by-ball.",
        accent="#22c55e",
        hold_ms=2500,
    )

    set_caption(page, "SCORER", "Switching to the 'I'm a scorer' tab and signing in", "#22c55e")
    page.get_by_role("button", name="I'm a scorer").click()
    page.wait_for_timeout(500)
    page.fill("#username", info["scorer_user"])
    page.wait_for_timeout(300)
    page.fill("#password", SCORER_PASS)
    page.wait_for_timeout(300)
    page.click('button[type="submit"]')
    page.wait_for_url(BASE + "/scorer", timeout=15000)
    page.wait_for_load_state("networkidle")
    set_caption(page, "SCORER", "Scorer Home — Assigned fixtures ready for live scoring", "#22c55e")
    page.wait_for_timeout(1900)
    save_shot(page, "10_scorer_home")

    # Go to Live Scoring page for Match 1
    page.goto(f"{BASE}/scorer/matches/{m1_id}/scoring", wait_until="networkidle")
    set_caption(page, "SCORER", f"Match Setup — Recording the Toss ({h_name} vs {a_name})", "#22c55e")
    page.wait_for_timeout(1500)
    save_shot(page, "11_scorer_toss")

    # Record toss via UI button
    home_btn = page.get_by_role("button", name=h_name)
    if home_btn.count() > 0:
        home_btn.first.click()
        page.wait_for_timeout(500)
    rec_toss = page.get_by_role("button", name="Record toss")
    if rec_toss.count() > 0:
        rec_toss.first.click()
        page.wait_for_timeout(1600)

    # Score live balls via the scorer API (updates live screen on each delivery!)
    sbase = f"/api/v1/scorer/matches/{m1_id}/scoring"
    state = browser_api("GET", sbase)
    if not state.get("tossWonByTeamId") and state.get("status") != "LIVE":
        try:
            state = browser_api("POST", f"{sbase}/toss",
                                {"wonByTeamId": home_id, "decision": "BAT"},
                                {"If-Match": str(state["version"])})
        except Exception:
            state = browser_api("GET", sbase)

    roster = browser_api("GET", f"{sbase}/roster")
    home_roster = [e for e in roster if e.get("teamId") == home_id]
    away_roster = [e for e in roster if e.get("teamId") == away_id]
    h0, h1 = home_roster[0]["squadMemberId"], home_roster[1]["squadMemberId"]
    a0, a1 = away_roster[0]["squadMemberId"], away_roster[1]["squadMemberId"]

    page.reload(wait_until="networkidle")
    set_caption(page, "SCORER", "Innings 1 underway — Live ball-by-ball console", "#22c55e")
    page.wait_for_timeout(1300)

    # Score an exciting first over visibly (4, 6, 1, Wide, 2, Dot, 4)
    striker, non_striker, bowler = h0, h1, a0
    inn1_seq = [
        (1, "FOUR", 4, False, "FOUR! Cracking drive through the covers"),
        (2, "SIX", 6, False, "SIX! Massive hit over the box roof"),
        (3, "ONE", 1, True, "Quick single — strike rotated"),
        (4, "WIDE", 1, False, "Wide ball — extra run added automatically"),
        (5, "TWO", 2, False, "Two runs pushed into the gap"),
        (6, "DOT", 0, False, "Dot ball — disciplined delivery"),
        (7, "FOUR", 4, False, "FOUR! Finishing the over in style"),
    ]
    ball_no = 1
    for _, ctrl, runs, swap, commentary in inn1_seq:
        next_s, next_ns = (non_striker, striker) if swap else (striker, non_striker)
        ball_body = {
            "ballNumber": ball_no,
            "control": ctrl,
            "runs": runs,
            "dismissal": None,
            "dismissedSquadMemberId": None,
            "strikerAfter": next_s,
            "nonStrikerAfter": next_ns,
            "bowlerSquadMemberId": bowler,
            "strikerSquadMemberId": striker,
            "nonStrikerSquadMemberId": non_striker,
        }
        try:
            state = browser_api("POST", f"{sbase}/balls", ball_body)
            ball_no += 1
            striker, non_striker = next_s, next_ns
        except Exception as e:
            log(f"Ball {ball_no} ({ctrl}) note: {e}")
        page.reload(wait_until="networkidle")
        set_caption(page, "SCORER", commentary, "#22c55e")
        page.wait_for_timeout(1100)

    save_shot(page, "12_scorer_live_over")

    # Add a few more deliveries for Over 2 (keeps scorecard rich for Viewer!)
    for ctrl, runs, swap in [("ONE", 1, True), ("FOUR", 4, False), ("TWO", 2, False),
                             ("DOT", 0, False), ("SIX", 6, False), ("ONE", 1, True)]:
        next_s, next_ns = (non_striker, striker) if swap else (striker, non_striker)
        try:
            browser_api("POST", f"{sbase}/balls", {
                "ballNumber": ball_no,
                "control": ctrl,
                "runs": runs,
                "dismissal": None,
                "dismissedSquadMemberId": None,
                "strikerAfter": next_s,
                "nonStrikerAfter": next_ns,
                "bowlerSquadMemberId": a1,
                "strikerSquadMemberId": striker,
                "nonStrikerSquadMemberId": non_striker,
            })
            ball_no += 1
            striker, non_striker = next_s, next_ns
        except Exception:
            break

    page.reload(wait_until="networkidle")
    set_caption(page, "SCORER", "Live scorecard updated — Over-by-over summary & ball history", "#22c55e")
    page.wait_for_timeout(1800)
    save_shot(page, "13_scorer_complete")

    # Log out Scorer
    browser_api("POST", "/api/v1/auth/logout", {})

    # ================================================================
    # ACT 3: VIEWER (PUBLIC — NO LOGIN REQUIRED)
    # ================================================================
    page.goto(BASE + "/v", wait_until="networkidle")
    show_chapter_card(
        page,
        "Act 3 of 3 · Viewer Portal",
        "Live Public Match Center",
        "Zero login required. Enter the 8-character viewer code for live scores, Big Screen broadcast, squads, standings & exports.",
        accent="#f59e0b",
        hold_ms=2600,
    )

    set_caption(page, "VIEWER", "Public portal (/v) — Entering the tournament viewer code", "#f59e0b")
    page.wait_for_timeout(1000)
    page.fill("#vc", vc)
    page.wait_for_timeout(500)
    page.get_by_role("button", name="Watch").click()
    page.wait_for_url(f"{BASE}/v/{vc_clean}", timeout=15000)
    page.wait_for_load_state("networkidle")
    set_caption(page, "VIEWER", "Tournament Overview — Privacy-safe public data only (no phones or fees)", "#f59e0b")
    page.wait_for_timeout(2200)
    save_shot(page, "14_viewer_overview")

    # Big Screen Broadcast Mode
    page.goto(f"{BASE}/v/{vc_clean}/big-screen", wait_until="networkidle")
    set_caption(page, "VIEWER", "Big Screen Mode — Ready for stadium TVs & projectors", "#f59e0b")
    page.wait_for_timeout(2400)
    save_shot(page, "15_viewer_big_screen")

    # Squads
    page.goto(f"{BASE}/v/{vc_clean}/squads", wait_until="networkidle")
    set_caption(page, "VIEWER", "Public Squads — Verified team rosters after auction", "#f59e0b")
    page.wait_for_timeout(2000)
    save_shot(page, "16_viewer_squads")

    # Fixtures
    page.goto(f"{BASE}/v/{vc_clean}/fixtures", wait_until="networkidle")
    set_caption(page, "VIEWER", "Fixtures — Live match status & full tournament schedule", "#f59e0b")
    page.wait_for_timeout(1900)

    # Scorecard
    page.goto(f"{BASE}/v/{vc_clean}/matches/{m1_id}", wait_until="networkidle")
    set_caption(page, "VIEWER", "Live / Official Scorecard — Full batting, bowling & over summary", "#f59e0b")
    page.wait_for_timeout(2200)
    smooth_scroll(page, 380)
    page.wait_for_timeout(1100)
    save_shot(page, "17_viewer_scorecard")

    # Standings
    page.goto(f"{BASE}/v/{vc_clean}/standings", wait_until="networkidle")
    set_caption(page, "VIEWER", "Standings & Net Run Rate — Real-time points table", "#f59e0b")
    page.wait_for_timeout(2200)
    save_shot(page, "18_viewer_standings")

    # Leaderboards
    page.goto(f"{BASE}/v/{vc_clean}/leaderboards", wait_until="networkidle")
    set_caption(page, "VIEWER", "Leaderboards — Top run scorers & wicket takers", "#f59e0b")
    page.wait_for_timeout(2100)
    save_shot(page, "19_viewer_leaderboards")

    # Exports
    page.goto(f"{BASE}/v/{vc_clean}/exports", wait_until="networkidle")
    set_caption(page, "VIEWER", "Public Exports — Shareable PDF, Excel & PNG summaries", "#f59e0b")
    page.wait_for_timeout(2000)
    save_shot(page, "20_viewer_exports")

    # ================================================================
    # OUTRO CARD
    # ================================================================
    clear_caption(page)
    show_chapter_card(
        page,
        "BoliBazz",
        "Ready for Tournament Day",
        "Organizer Control  ·  Scorer Ball-by-Ball  ·  Live Viewer Portal\nIsolated, privacy-safe, and built for local box cricket.",
        accent="#f59e0b",
        hold_ms=3400,
    )

    video_path = page.video.path()
    context.close()
    browser.close()

    if video_path and Path(video_path).exists():
        shutil.copy2(video_path, OUT_VIDEO)
        size_mb = OUT_VIDEO.stat().st_size / (1024 * 1024)
        log(f"SUCCESS! Demo video saved to {OUT_VIDEO} ({size_mb:.2f} MB)")
    else:
        raise RuntimeError("Playwright did not produce a video file!")


def main():
    wait_for_server()
    with sync_playwright() as p:
        info = prepare_tournament(p)
        record_demo(p, info)


if __name__ == "__main__":
    main()
