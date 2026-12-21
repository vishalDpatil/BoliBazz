import os, re, sys, json, time
from playwright.sync_api import sync_playwright, expect
BASE = "http://localhost:8080"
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
        fn(); print("PASS", name)
    except Exception as e:
        problems.append((name, (str(e) or repr(e))[:300])); print("FAIL", name, (str(e) or repr(e))[:300])
answers = {}
def on_dialog(d):
    msg = d.message
    for k, v in answers.items():
        if k in msg:
            d.accept(v) if v is not None else d.accept(); return
    d.accept()

with sync_playwright() as p:
    b = p.chromium.launch()
    def phone():
        ctx = b.new_context(viewport={"width": 390, "height": 844}, device_scale_factor=1, is_mobile=True, has_touch=True)
        pg = ctx.new_page()
        pg.on("dialog", on_dialog)
        pg.on("console", lambda m: m.type == "error" and "401" not in m.text and "403" not in m.text and "422" not in m.text and "404" not in m.text and "423" not in m.text and "409" not in m.text and problems.append(("console", m.text[:200])))
        pg.on("pageerror", lambda e: problems.append(("pageerror", str(e)[:200])))
        return ctx, pg
    actx, a = phone()   # admin
    def s1():
        a.goto(BASE + "/"); a.wait_for_url("**/login"); shot(a, "sign-in")
        a.fill("#username", "admin"); a.fill("#password", "change-me-first"); a.click("button[type=submit]")
        a.wait_for_url("**/change-password"); shot(a, "forced-password-change")
        a.fill("#current", "change-me-first"); a.fill("#next", "steady umpire 2026"); a.click("button[type=submit]")
        a.wait_for_selector("text=No tournaments yet"); shot(a, "my-tournaments-empty")
    step("admin first sign-in + forced password change", s1)
    temp = {}
    def s2():
        a.click("text=Admin"); a.wait_for_selector("text=Add organizer")
        a.fill("#ou", "vikas"); a.fill("#od", "Vikas Patil"); a.fill("#op", "9876543210"); a.click("button:has-text('Add organizer')")
        a.wait_for_selector(".code"); temp["vikas"] = a.locator(".code").inner_text().strip(); shot(a, "admin-organizer-temp-password")
    step("admin adds organizer, temp password shown once", s2)
    vctx, v = phone()
    def s3():
        v.goto(BASE + "/login"); v.fill("#username", "vikas"); v.fill("#password", temp["vikas"]); v.click("button[type=submit]")
        v.wait_for_url("**/change-password"); v.fill("#current", temp["vikas"]); v.fill("#next", "boundary rope 99"); v.click("button[type=submit]")
        v.wait_for_selector("text=My tournaments")
    step("organizer first sign-in", s3)
    def s4():
        v.fill("#tname", "Diwali Cup"); v.click("button:has-text('Create tournament')")
        v.wait_for_url("**/setup"); v.wait_for_selector("#f-teamCount"); shot(v, "setup-defaults")
        v.fill("#f-teamCount", "8"); v.wait_for_selector(".impact .changed"); time.sleep(0.5)
        shot(v, "setup-phone-view", full=False)
        v.click(".impact summary"); time.sleep(0.3)
        txt = v.locator(".impact").inner_text(); assert "48 → 64" in txt and "15 → 28" in txt, txt
        v.locator(".impact").screenshot(path=f"{OUT}/{n[0]+1:02d}-impact-48-to-64.png"); n[0] += 1
    step("AC-SET-01 impact preview 48 -> 64, 15 -> 28", s4)
    def s5():
        for f in ["batMax", "bowlMax", "arMax"]: v.fill(f"#f-{f}", "2")
        v.fill("#f-batMin", "1"); v.fill("#f-bowlMin", "1"); v.fill("#f-arMin", "1")
        v.wait_for_selector("text=Role maximums add up to 6, less than the squad size of 8.")
        assert v.get_by_role("button", name="Save settings", exact=True).is_disabled()
        shot(v, "role-limits-blocked", full=False)
        v.fill("#f-batMax", "4"); v.fill("#f-bowlMax", "4"); v.fill("#f-arMax", "3"); v.fill("#f-batMin", "2"); v.fill("#f-bowlMin", "2")
        v.wait_for_function("!document.querySelector('.alert.error')"); time.sleep(0.5)
        v.get_by_role("button", name="Save settings", exact=True).click(); v.wait_for_selector("text=Settings saved.")
    step("AC-SET-02 blocked save, then save 8 teams", s5)
    def s6():
        v.fill("#pgn", "Platinum"); v.fill("#pgp", "2000"); v.click("button:has-text('Add price group')")
        v.wait_for_selector("text=If a team buys only Platinum players at 2,000, it can't fill its squad.")
        shot(v, "price-group-warning", full=False)
        answers["Template name"] = "Club standard"; answers["Also save team names"] = None
        v.click("button:has-text('Save settings as template')"); v.wait_for_selector("text=Saved as template")
    step("price group warning (W-02) + save as template", s6)
    def s7():
        v.click("nav >> text=Teams"); v.wait_for_selector(".teamlist li")
        expect(v.locator(".teamlist li")).to_have_count(8)
        row = v.locator(".teamlist li").first
        row.locator("input").nth(0).fill("Kings"); row.locator("input").nth(1).fill("KNG"); row.locator("button:has-text('Save')").click()
        row.locator("text=✓ Saved").wait_for()
        row.locator("input[type=file]").set_input_files(os.path.join(os.path.dirname(__file__), "..", "app", "src", "test", "resources", "images", "rotated-phone.jpg"))
        v.wait_for_selector(".teamlist li img.badge"); time.sleep(0.5); shot(v, "teams-with-logo")
    step("rename team + upload phone logo", s7)
    codes = {}
    def s8():
        v.click("nav >> text=Access"); v.wait_for_selector(".code")
        codes["old"] = v.locator(".code").first.inner_text().strip()
        v.click("button:has-text('Create scorer login')"); v.wait_for_selector("text=temporary password (shown once)")
        codes["scorerUser"] = v.locator("[role=dialog] strong").inner_text().strip()
        codes["scorerTemp"] = v.locator("[role=dialog] .code").inner_text().strip()
        shot(v, "access-scorer-created")
        v.click("[role=dialog] >> text=Done")
    step("access page + create scorer login", s8)
    wctx, w = phone()
    def s9():
        w.goto(BASE + "/v"); w.fill("#vc", codes["old"][:4].lower() + " " + codes["old"][4:].lower()); w.click("button[type=submit]")
        w.wait_for_selector("text=Viewing (read-only)"); w.wait_for_selector("img.badge"); time.sleep(0.5); shot(w, "viewer-page")
        text = w.inner_text("main"); assert "9876543210" not in text and "registration" not in text.lower(), text
    step("viewer enters code (typed lower-case with space) and sees logo", s9)
    def s10():
        answers["Make a new viewer code"] = None
        v.click("button:has-text('Make a new code')"); v.wait_for_function(f"document.querySelector('.code').innerText.trim() !== '{codes['old']}'")
        w.reload(); w.wait_for_selector("text=Can't open this tournament"); shot(w, "viewer-old-code-rejected")
    step("AC-ACC-05 regenerated code cuts off old link", s10)
    sctx, s = phone()
    def s11():
        s.goto(BASE + "/login"); s.click("text=I'm a scorer"); s.fill("#username", codes["scorerUser"]); s.fill("#password", codes["scorerTemp"])
        s.click("button[type=submit]"); s.wait_for_url("**/change-password"); s.fill("#current", codes["scorerTemp"]); s.fill("#next", "scorer pencil 77")
        s.click("button[type=submit]"); s.wait_for_url("**/scorer"); s.wait_for_selector("text=Diwali Cup"); shot(s, "scorer-home")
        s.goto(BASE + "/"); s.wait_for_url("**/scorer")
    step("scorer signs in, sets password, can't reach organizer screens", s11)
    def s12():
        v.goto(BASE + "/"); v.wait_for_selector("text=New tournament")
        v.fill("#tname", "Sunday League"); v.select_option("#tsource", "TOURNAMENT"); v.select_option("#tsid", label="Diwali Cup")
        v.check("input[type=checkbox]"); shot(v, "new-from-template", full=False)
        v.click("button:has-text('Create tournament')"); v.wait_for_url("**/setup")
        v.click("nav >> text=Teams"); v.wait_for_selector(".teamlist li")
        expect(v.locator(".teamlist li").first.locator("input").first).to_have_value("Kings")
        expect(v.locator(".teamlist li").first.locator("img.badge")).to_have_count(1)
        shot(v, "copy-has-kings-and-logo", full=False)
        v.click("nav >> text=Access"); v.wait_for_selector("text=No scorer login yet")
    step("AC-SET-03 copy Diwali Cup with teams: Kings + logo come, scorer does not", s12)
    def s13():
        v.click("nav >> text=Setup"); v.wait_for_selector("button:has-text('Archive')")
        v.click("button:has-text('Archive')"); v.wait_for_selector("text=This tournament is archived and read-only")
        assert v.locator("#f-teamCount").is_disabled(); shot(v, "archived-read-only", full=False)
        v.click("button:has-text('Unarchive')"); v.wait_for_function("!document.body.innerText.includes('archived and read-only')")
    step("archive makes it read-only; unarchive", s13)
    def s14():
        a.goto(BASE + "/admin"); a.wait_for_selector("text=All tournaments"); shot(a, "admin-overview")
        answers["Disable vikas"] = None
        a.locator(".card", has_text="@vikas").locator("button:has-text('Disable')").click(); a.wait_for_selector("text=Disabled")
        v.goto(BASE + "/"); v.wait_for_url("**/login", timeout=10000)
        a.locator(".card", has_text="@vikas").locator("button:has-text('Enable')").click(); a.wait_for_selector("button:has-text('Disable')")
    step("admin disables organizer -> session ends -> sign-in page", s14)
    def s15():
        xctx, x = phone()
        x.goto(BASE + "/login")
        for i in range(5):
            x.fill("#username", "vikas"); x.fill("#password", f"wrong-guess-{i}"); x.click("button[type=submit]"); x.wait_for_selector(".alert.error"); time.sleep(0.2)
        x.wait_for_selector("text=Too many wrong passwords from this device"); shot(x, "lock-out-this-device", full=False)
    step("C-65 lock-out message after 5 wrong passwords", s15)
    def s16():
        # sanity: the in-memory lock is per device; our browser contexts share one address, so prove 'other device' via API test instead
        v.goto(BASE + "/login"); v.fill("#username", "vikas"); v.fill("#password", "boundary rope 99"); v.click("button[type=submit]")
        v.wait_for_selector("text=Too many wrong passwords from this device")
    step("same address is locked too (expected: one machine = one device here)", s16)
    def s17():
        w.goto(BASE + "/v"); w.wait_for_function("navigator.serviceWorker && navigator.serviceWorker.ready.then(() => true)")
        w.wait_for_function("navigator.serviceWorker.controller !== null", timeout=10000) if False else None
        w.reload(); w.wait_for_function("navigator.serviceWorker.controller !== null", timeout=10000)
        man = w.evaluate("fetch('/manifest.json').then(r => r.json())"); assert man["display"] == "standalone"
        wctx.set_offline(True); w.goto(BASE + "/v"); w.wait_for_selector("text=Watch a tournament"); shot(w, "offline-app-shell")
        wctx.set_offline(False)
    step("PWA: service worker controls page; opens offline", s17)
    b.close()
print("\nSCREENSHOTS", len(log)); print("PROBLEMS", json.dumps(problems, indent=1))
