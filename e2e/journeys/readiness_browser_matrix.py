"""Read-only Playwright browser and accessibility checks against synthetic tournament data."""

import json
import os
import re
from html import escape
from pathlib import Path
from urllib.parse import urlsplit

from playwright.sync_api import expect, sync_playwright


BASE = os.environ["BASE"].rstrip("/")
SOURCE = Path(os.environ["READINESS_BROWSER_SEED"])
OUT = Path(os.environ.get("READINESS_MATRIX_OUT", "e2e/artifacts/readiness-browser-matrix"))
AXE = Path(os.environ["READINESS_AXE_JS"])
CASES = [
    ("chromium", "desktop", "Desktop Chrome"),
    ("chromium", "android", "Pixel 7"),
    ("chromium", "tablet", "iPad Mini"),
    ("firefox", "desktop", "Desktop Firefox"),
    ("firefox", "mobile-viewport", None),
    ("webkit", "desktop", "Desktop Safari"),
    ("webkit", "iphone", "iPhone 13"),
]
WCAG = ["wcag2a", "wcag2aa", "wcag21a", "wcag21aa", "wcag22aa"]
PUBLIC_PAGES = {"overview": "", "auction": "/auction", "squads": "/squads", "fixtures": "/fixtures",
                "standings": "/standings", "leaderboards": "/leaderboards", "exports": "/exports"}
ORGANIZER_PAGES = ["setup", "teams", "applicants", "access", "auction", "auction-history",
                   "squads", "fixtures", "standings", "leaderboards", "exports"]


def audit(page, key, path):
    response = page.goto(BASE + path, wait_until="domcontentloaded")
    assert response and response.ok, f"Navigation failed for {key}"
    expect(page.locator("main").first).to_be_visible()
    expect(page.get_by_text(re.compile(r"^Loading(?: [^.]*)?…$")).first).to_be_hidden(timeout=15000)
    result = page.evaluate(
        """async tags => {
          await document.fonts.ready;
          const result = await axe.run(document, { runOnly: {type: 'tag', values: tags} });
          const root = document.documentElement;
          return {
            accessibility: {version: result.testEngine.version, passes: result.passes.length,
              manualReview: result.incomplete.map(v => v.id),
              violations: result.violations.map(v => ({
                id: v.id, impact: v.impact, nodes: v.nodes.map(n => ({target: n.target, summary: n.failureSummary}))
              }))},
            pageWidth: root.clientWidth, documentWidth: root.scrollWidth,
            smallControls: [...document.querySelectorAll('button, a, input, select, textarea')]
              .filter(el => {
                const box = el.getBoundingClientRect();
                return box.width > 1 && box.height > 1 && (box.width < 24 || box.height < 24);
              }).map(el => (el.getAttribute('aria-label') || el.innerText || el.id || el.tagName).trim().slice(0, 90))
          };
        }""", WCAG,
    )
    keyboard = []
    for _ in range(4):
        page.keyboard.press("Tab")
        keyboard.append(page.evaluate("""() => {
          const el = document.activeElement;
          return {tag: el.tagName, label: (el.innerText || el.getAttribute('aria-label') || '').trim().slice(0, 60)};
        }"""))
    overflow = result["documentWidth"] > result["pageWidth"] + 2
    result.update(key=key, keyboard=keyboard, pageOverflow=overflow,
                  status="FAIL" if overflow or result["accessibility"]["violations"] else "PASS")
    if result["status"] == "FAIL":
        filename = f"{key}.png"
        page.screenshot(path=OUT / filename)
        result["screenshot"] = filename
    return result


def report(rows):
    (OUT / "results.json").write_text(json.dumps(rows, indent=2, ensure_ascii=False), encoding="utf-8")
    items = []
    for row in rows:
        violations = ", ".join(v["id"] for v in row.get("accessibility", {}).get("violations", []))
        overflow = "Page overflow" if row.get("pageOverflow") else ""
        note = " · ".join(filter(None, (violations, overflow, row.get("error", ""))))
        screenshot = row.get("screenshot")
        image = f'<a href="{escape(screenshot)}">Screenshot</a>' if screenshot else ""
        items.append(f"<tr><td>{escape(row['key'])}</td><td>{row['status']}</td>"
                     f"<td>{escape(note)}</td><td>{image}</td></tr>")
    (OUT / "index.html").write_text(
        "<!doctype html><html lang='en'><meta charset='utf-8'><title>Playwright browser matrix</title>"
        "<style>body{font:1rem system-ui;margin:2rem}table{border-collapse:collapse}"
        "th,td{border:1px solid #aaa;padding:.5rem;text-align:left}</style>"
        "<h1>Playwright browser matrix</h1><p>Axe WCAG A and AA rules through 2.2. "
        'The <a href="results.json">JSON report</a> includes keyboard and touch-target observations.</p>'
        "<table><thead><tr><th>Case</th><th>Result</th><th>Finding</th><th>Evidence</th></tr></thead>"
        f"<tbody>{''.join(items)}</tbody></table></html>", encoding="utf-8",
    )


def audit_routes(browser, options, prefix, routes, rows):
    context = browser.new_context(**options)
    context.add_init_script(path=AXE)
    page = context.new_page()
    if prefix.endswith("-organizer"):
        page.goto(f"{BASE}/login")
        page.locator("#username").fill(os.environ["READINESS_MATRIX_ORG"])
        page.locator("#password").fill(os.environ["READINESS_MATRIX_ORG_PASSWORD"])
        page.locator("button[type=submit]").click()
        expect(page.get_by_role("heading", name="Active tournaments")).to_be_visible()
    context.tracing.start(screenshots=True, snapshots=True)
    failed = False
    try:
        for name, path in routes.items():
            key = f"{prefix}-{name}"
            try:
                row = audit(page, key, path)
            except Exception as error:
                row = {"key": key, "status": "FAIL", "error": str(error)}
                page.screenshot(path=OUT / f"{key}.png")
                row["screenshot"] = f"{key}.png"
            failed |= row["status"] == "FAIL"
            rows.append(row)
            print(row["status"], key, flush=True)
            report(rows)
    finally:
        context.tracing.stop(path=OUT / f"{prefix}-trace.zip" if failed else None)
        context.close()


def main():
    if urlsplit(BASE).hostname not in {"127.0.0.1", "localhost", "::1"}:
        raise SystemExit("Use the isolated loopback runtime for the readiness browser matrix.")
    OUT.mkdir(parents=True, exist_ok=True)
    source = json.loads(SOURCE.read_text(encoding="utf-8"))
    viewer_path = f"/v/{source['viewerCode']}"
    public = {name: viewer_path + path for name, path in PUBLIC_PAGES.items()}
    if source["officialMatches"]:
        public["official-scorecard"] = viewer_path + f"/matches/{source['officialMatches'][-1]['id']}"
    organizer = {name: f"/t/{source['tournamentId']}/{name}" for name in ORGANIZER_PAGES}
    rows = []
    with sync_playwright() as playwright:
        for engine, form, device in CASES:
            browser = getattr(playwright, engine).launch()
            try:
                if device:
                    options = dict(playwright.devices[device])
                    options.pop("default_browser_type", None)
                else:
                    options = {"viewport": {"width": 390, "height": 844}, "has_touch": True}
                prefix = f"{engine}-{form}"
                audit_routes(browser, options, prefix + "-public", public, rows)
                if os.environ.get("READINESS_MATRIX_ORG"):
                    audit_routes(browser, options, prefix + "-organizer", organizer, rows)
            finally:
                browser.close()
    if any(row["status"] == "FAIL" for row in rows):
        raise SystemExit(1)


if __name__ == "__main__":
    main()
