import json
import os
from pathlib import Path
from playwright.sync_api import sync_playwright

BASE = os.environ.get('BASE', 'http://127.0.0.1:8080').rstrip('/')
TID = os.environ['ACTIVE_TID']
USER = os.environ.get('BOLIBAZZ_AUDIT_USERNAME', 'admin')
PASSWORD = os.environ['BOLIBAZZ_AUDIT_PASSWORD']
OUT = Path(os.environ.get('ORGANIZER_A11Y_OUT', 'e2e/artifacts/organizer-accessibility'))
OUT.mkdir(parents=True, exist_ok=True)
AXE = Path('e2e/browser-tools/node_modules/axe-core/axe.min.js').read_text(encoding='utf-8')
routes = ['setup', 'teams', 'applicants', 'auction', 'fixtures', 'standings']
results = []

with sync_playwright() as p:
    browser = p.chromium.launch()
    for viewport_name, width, height in [('desktop', 1440, 900), ('mobile', 390, 844)]:
        context = browser.new_context(viewport={'width': width, 'height': height}, is_mobile=width < 500, has_touch=width < 500)
        page = context.new_page()
        page.goto(BASE + '/login', wait_until='networkidle')
        page.fill('#username', USER)
        page.fill('#password', PASSWORD)
        page.get_by_role('button', name='Sign in', exact=True).click()
        page.wait_for_url('**/')
        for route in routes:
            url = f'{BASE}/t/{TID}/{route}'
            page.goto(url, wait_until='networkidle')
            page.wait_for_timeout(500)
            page.add_script_tag(content=AXE)
            report = page.evaluate("""async () => {
              const r = await axe.run(document, { runOnly: { type: 'tag', values: ['wcag2a', 'wcag2aa'] } });
              return { violations: r.violations, passes: r.passes.length, incomplete: r.incomplete.length };
            }""")
            overflow = page.evaluate('() => ({width: innerWidth, scrollWidth: document.documentElement.scrollWidth})')
            key = f'{viewport_name}-{route}'
            page.screenshot(path=str(OUT / f'{key}.png'), full_page=True)
            results.append({'viewport': viewport_name, 'route': route, 'url': page.url, 'axeViolations': len(report['violations']), 'axePasses': report['passes'], 'axeIncomplete': report['incomplete'], 'overflow': overflow})
        context.close()
    browser.close()

summary = {'results': results, 'pass': sum(1 for r in results if r['axeViolations'] == 0 and r['overflow']['scrollWidth'] <= r['overflow']['width'] + 2), 'fail': sum(1 for r in results if r['axeViolations'] > 0 or r['overflow']['scrollWidth'] > r['overflow']['width'] + 2)}
(OUT / 'summary.json').write_text(json.dumps(summary, indent=2), encoding='utf-8')
print(json.dumps(summary, indent=2))
if summary['fail']:
    raise SystemExit(1)
