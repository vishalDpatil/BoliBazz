import json
import os
import sys
from pathlib import Path

from playwright.sync_api import sync_playwright


BASE = os.environ.get("BASE", "http://localhost:8080").rstrip("/")
TID = os.environ["ACTIVE_TID"]
MATCH_ID = os.environ["ACTIVE_MATCH_ID"]
VIEWER_CODE = os.environ["ACTIVE_VIEWER_CODE"]
SCORER_USER = os.environ["ACTIVE_SCORER_USER"]
SCORER_PASSWORD = os.environ["ACTIVE_SCORER_PASSWORD"]
OUT = Path(os.environ.get("BROWSER_OUT", "e2e/artifacts/browser-matrix"))
OUT.mkdir(parents=True, exist_ok=True)
AXE = Path("e2e/browser-tools/node_modules/axe-core/axe.min.js").read_text(encoding="utf-8")

results = []


def record(browser, viewport, name, status, details=None):
    row = {"browser": browser, "viewport": viewport, "check": name, "status": status}
    if details is not None:
        row["details"] = details
    results.append(row)
    print(status, browser, viewport, name, details or "")


def axe_check(page, browser, viewport, label):
    page.add_script_tag(content=AXE)
    report = page.evaluate("""async () => {
        const r = await axe.run(document, {
          runOnly: { type: 'tag', values: ['wcag2a', 'wcag2aa'] }
        });
        return { violations: r.violations, passes: r.passes.length, incomplete: r.incomplete.length };
    }""")
    (OUT / f"{browser}-{viewport}-{label}-axe.json").write_text(json.dumps(report, indent=2), encoding="utf-8")
    if report["violations"]:
        record(browser, viewport, f"axe-{label}", "FAIL", [
            {"id": v["id"], "impact": v["impact"], "nodes": len(v["nodes"])}
            for v in report["violations"]
        ])
    else:
        record(browser, viewport, f"axe-{label}", "PASS", {"passes": report["passes"], "incomplete": report["incomplete"]})


def keyboard_check(page, browser, viewport, label):
    focused = []
    for _ in range(12):
        page.keyboard.press("Tab")
        focused.append(page.evaluate("""() => {
            const e = document.activeElement;
            return e ? {tag: e.tagName, id: e.id, role: e.getAttribute('role'), text: (e.innerText || e.getAttribute('aria-label') || '').trim().slice(0, 80)} : null;
        }"""))
    valid = sum(1 for item in focused if item and (item["tag"] in {"A", "BUTTON", "INPUT", "SELECT", "TEXTAREA"} or item["role"]))
    page.screenshot(path=str(OUT / f"{browser}-{viewport}-{label}-keyboard.png"), full_page=False)
    keyboard_status = "PASS" if valid >= 8 else ("WARN" if browser == "webkit" else "FAIL")
    record(browser, viewport, f"keyboard-{label}", keyboard_status, {"focusedControls": valid, "sequence": focused})


def touch_target_check(page, browser, viewport, label):
    small = page.evaluate("""() => [...document.querySelectorAll('button, a, input, select, textarea')]
      .map(e => ({tag: e.tagName, text: (e.innerText || e.getAttribute('aria-label') || '').trim().slice(0, 60), rect: e.getBoundingClientRect().toJSON()}))
      .filter(x => x.rect.width > 0 && x.rect.height > 0 && (x.rect.width < 24 || x.rect.height < 24))""")
    record(browser, viewport, f"touch-targets-{label}", "PASS" if not small else "WARN", {"minimumPx": 24, "underMinimum": small[:20], "count": len(small)})


def overflow_check(page, browser, viewport, label):
    info = page.evaluate("""() => ({
      width: window.innerWidth,
      scrollWidth: document.documentElement.scrollWidth,
      height: window.innerHeight,
      bodyHeight: document.body.scrollHeight
    })""")
    record(browser, viewport, f"responsive-overflow-{label}", "PASS" if info["scrollWidth"] <= info["width"] + 2 else "FAIL", info)


with sync_playwright() as p:
    browsers = {"chromium": p.chromium, "firefox": p.firefox, "webkit": p.webkit}
    viewports = {
        "desktop": {"width": 1440, "height": 900, "is_mobile": False, "has_touch": False},
        "tablet": {"width": 834, "height": 1112, "is_mobile": True, "has_touch": True},
        "mobile": {"width": 390, "height": 844, "is_mobile": True, "has_touch": True},
    }
    for browser_name, browser_type in browsers.items():
        browser = browser_type.launch()
        for viewport_name, vp in viewports.items():
            context = browser.new_context(
                viewport={"width": vp["width"], "height": vp["height"]},
                is_mobile=vp["is_mobile"],
                has_touch=vp["has_touch"],
                device_scale_factor=1,
            )
            page = context.new_page()
            page.goto(f"{BASE}/login", wait_until="networkidle")
            page.get_by_role("button", name="I'm a scorer", exact=True).click()
            page.fill("#username", SCORER_USER)
            page.fill("#password", SCORER_PASSWORD)
            page.get_by_role("button", name="Sign in", exact=True).click()
            page.wait_for_url("**/scorer")
            page.wait_for_load_state("networkidle")
            record(browser_name, viewport_name, "scorer-login-and-match-center", "PASS", page.url)
            page.screenshot(path=str(OUT / f"{browser_name}-{viewport_name}-scorer-center.png"), full_page=True)
            axe_check(page, browser_name, viewport_name, "scorer-center")
            keyboard_check(page, browser_name, viewport_name, "scorer-center")
            touch_target_check(page, browser_name, viewport_name, "scorer-center")
            overflow_check(page, browser_name, viewport_name, "scorer-center")

            page.goto(f"{BASE}/scorer/matches/{MATCH_ID}/scoring", wait_until="networkidle")
            page.wait_for_selector("text=BALL-BY-BALL KEYPAD")
            body = page.locator("body").inner_text()
            live_ok = "Innings" in body or "LIVE" in body or "Live" in body
            record(browser_name, viewport_name, "active-live-scorecard-visible", "PASS" if live_ok else "FAIL", body[:300])
            page.screenshot(path=str(OUT / f"{browser_name}-{viewport_name}-live-scoring.png"), full_page=True)
            axe_check(page, browser_name, viewport_name, "live-scoring")
            keyboard_check(page, browser_name, viewport_name, "live-scoring")
            touch_target_check(page, browser_name, viewport_name, "live-scoring")
            overflow_check(page, browser_name, viewport_name, "live-scoring")

            page.goto(f"{BASE}/v/{VIEWER_CODE}/matches/{MATCH_ID}", wait_until="networkidle")
            page.wait_for_selector("body")
            viewer_text = page.locator("body").inner_text()
            viewer_ok = "MATCH CENTER" in viewer_text and "LIVE SCORECARD" in viewer_text
            private_words = [word for word in ("phone", "refund", "registration token", "top-up cash") if word.lower() in viewer_text.lower()]
            record(browser_name, viewport_name, "public-viewer-scorecard", "PASS" if viewer_ok and not private_words else "FAIL", {"privateWords": private_words})
            page.screenshot(path=str(OUT / f"{browser_name}-{viewport_name}-viewer.png"), full_page=True)
            axe_check(page, browser_name, viewport_name, "viewer")
            overflow_check(page, browser_name, viewport_name, "viewer")
            context.close()
        browser.close()

summary = {
    "base": BASE,
    "matchId": MATCH_ID,
    "results": results,
    "pass": sum(1 for r in results if r["status"] == "PASS"),
    "fail": sum(1 for r in results if r["status"] == "FAIL"),
    "warn": sum(1 for r in results if r["status"] == "WARN"),
}
(OUT / "summary.json").write_text(json.dumps(summary, indent=2), encoding="utf-8")
print(json.dumps({k: summary[k] for k in ("pass", "fail", "warn")}, indent=2))
if summary["fail"]:
    sys.exit(1)
