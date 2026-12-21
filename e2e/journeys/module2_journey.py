import os, sys, json, time
from playwright.sync_api import sync_playwright, expect

BASE = "http://localhost:8080"
OUT = sys.argv[1]
os.makedirs(OUT, exist_ok=True)
PHOTO = os.path.join(os.path.dirname(__file__), "..", "app", "src", "test", "resources", "images", "rotated-phone.jpg")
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
        problems.append((name, (str(e) or repr(e))[:300]))
        print("FAIL", name, (str(e) or repr(e))[:300])


with sync_playwright() as p:
    b = p.chromium.launch()

    def phone():
        ctx = b.new_context(viewport={"width": 390, "height": 844}, device_scale_factor=1, is_mobile=True, has_touch=True)
        pg = ctx.new_page()
        pg.on("pageerror", lambda e: problems.append(("pageerror", str(e)[:200])))
        return ctx, pg

    actx, a = phone()  # admin

    def s1():
        a.goto(BASE + "/"); a.wait_for_url("**/login")
        a.fill("#username", "admin"); a.fill("#password", "change-me-first"); a.click("button[type=submit]")
        a.wait_for_url("**/change-password")
        a.fill("#current", "change-me-first"); a.fill("#next", "silly wicketkeeper 2026"); a.click("button[type=submit]")
        a.wait_for_selector("text=No tournaments yet")
    step("admin first sign-in + forced password change", s1)

    temp = {}

    def s2():
        a.click("text=Admin"); a.wait_for_selector("text=Add organizer")
        a.fill("#ou", "priya"); a.fill("#od", "Priya Organizer"); a.fill("#op", "9876500001")
        a.click("button:has-text('Add organizer')")
        a.wait_for_selector(".code"); temp["priya"] = a.locator(".code").inner_text().strip()
    step("admin adds organizer priya", s2)

    pctx, v = phone()  # priya, the organizer

    def s3():
        v.goto(BASE + "/login"); v.fill("#username", "priya"); v.fill("#password", temp["priya"])
        v.click("button[type=submit]"); v.wait_for_url("**/change-password")
        v.fill("#current", temp["priya"]); v.fill("#next", "crooked boundary rope 71"); v.click("button[type=submit]")
        v.wait_for_selector("text=My tournaments")
    step("organizer first sign-in", s3)

    def s4():
        v.fill("#tname", "Spring Trials"); v.click("button:has-text('Create tournament')")
        v.wait_for_url("**/setup"); v.wait_for_selector("#f-teamCount")
        # Small pool (3 teams x 2 players = 6) so the whole auction-pool journey fits in a short demo.
        # League (no playoffs) allows just 2 teams; playing side and overs must shrink to match the squad.
        v.select_option("#f-format", "LEAGUE")
        v.fill("#f-teamCount", "3"); v.fill("#f-squadSize", "2")
        v.fill("#f-playingSide", "2"); v.fill("#f-oversPerSide", "2")
        for f in ["batMin", "bowlMin", "arMin"]: v.fill(f"#f-{f}", "0")
        for f in ["batMax", "bowlMax", "arMax"]: v.fill(f"#f-{f}", "2")
        v.fill("#f-registrationFeeInr", "300")
        v.select_option("#f-photoRequired", "yes")
        time.sleep(1.5)
        if v.locator(".alert.error").count():
            raise AssertionError("blocked: " + v.locator(".alert.error").inner_text())
        shot(v, "setup-small-pool-and-fee", full=False)
        v.get_by_role("button", name="Save settings", exact=True).click()
        v.wait_for_selector("text=Settings saved.")
    step("AC-SET setup: 2x2 pool, registration fee 300, photo required", s4)

    codes = {}

    def s5():
        v.click("nav >> text=Access"); v.wait_for_selector(".code")
        codes["viewer"] = v.locator(".code").first.inner_text().strip()
        url = v.locator("h2:has-text('Registration link') + p + p").inner_text().strip()
        codes["token"] = url.rstrip("/").split("/")[-1]
        shot(v, "access-registration-link", full=False)
    step("access page: copy registration link + viewer code", s5)

    rctx, r1 = phone()  # player 1, self-registering

    def s6():
        r1.goto(f"{BASE}/r/{codes['token']}")
        r1.wait_for_selector("#reg-name")
        r1.fill("#reg-name", "Virat Smoke"); r1.fill("#reg-phone", "9000000011")
        r1.get_by_label("Batting").check()
        r1.set_input_files("#reg-photo", PHOTO)
        shot(r1, "registration-form-filled", full=False)
        r1.click("button:has-text('Submit application')")
        r1.wait_for_selector("text=The organizer will confirm your payment")
        shot(r1, "registration-confirmation")
    step("AC-REG-01 player self-registers with a photo", s6)

    hctx, r2 = phone()  # helper, registering player 2

    def s7():
        r2.goto(f"{BASE}/r/{codes['token']}")
        r2.wait_for_selector("#reg-name")
        r2.fill("#reg-name", "Priya Smoke"); r2.fill("#reg-phone", "9000000012")
        r2.get_by_label("Batting").check(); r2.get_by_label("Bowling").check()
        r2.select_option("#reg-who", "HELPER")
        r2.set_input_files("#reg-photo", PHOTO)
        r2.click("button:has-text('Submit application')")
        r2.wait_for_selector("text=The organizer will confirm your payment")
    step("AC-REG-01 helper registers a second player, both skills", s7)

    def s8():
        v.click("nav >> text=Applicants"); v.wait_for_selector(".teamlist li")
        expect(v.locator(".teamlist li")).to_have_count(2)
        expect(v.locator("text=0 of 6 places filled")).to_be_visible()
        shot(v, "applicants-list-both-submitted")
    step("applicants list shows both submissions, pool 0 of 6", s8)

    def s9():
        row = v.locator(".teamlist li", has_text="Virat Smoke")
        row.locator("button").first.click()  # expand
        row.get_by_role("button", name="Mark payment verified").click()
        row.locator("text=Payment verified").first.wait_for()
        shot(v, "virat-payment-verified", full=False)
    step("C-67 organizer verifies Virat's payment", s9)

    def s10():
        row = v.locator(".teamlist li", has_text="Virat Smoke")
        row.locator("select").first.select_option("BATSMAN")
        row.get_by_role("button", name="Approve", exact=True).click()
        row.locator("text=Approved as Batsman").wait_for()
        shot(v, "virat-approved-batsman", full=False)
        expect(v.locator("text=1 of 6 places filled")).to_be_visible()
    step("AC-APP-03 approve Virat as Batsman, pool updates to 1 of 6", s10)

    def s11():
        row = v.locator(".teamlist li", has_text="Priya Smoke")
        row.locator("button").first.click()
        row.get_by_role("button", name="Mark payment verified").click()
        row.locator("text=Payment verified").first.wait_for()
        row.get_by_role("button", name="Release (refund)").click()
        row.locator("text=Released").first.wait_for()
        shot(v, "priya-released-with-refund", full=False)
    step("AC-FEE-02 verify then release Priya (paid, not needed) with a refund", s11)

    def s12():
        v.locator("text=Refunds").scroll_into_view_if_needed()
        expect(v.locator("text=Priya Smoke").last).to_be_visible()
        expect(v.locator("text=₹300")).to_be_visible()
        shot(v, "refunds-ledger")
    step("refunds ledger shows the ₹300 refund", s12)

    wctx, w = phone()

    def s13():
        w.goto(BASE + "/v"); w.fill("#vc", codes["viewer"][:4].lower() + " " + codes["viewer"][4:].lower())
        w.click("button[type=submit]")
        w.wait_for_selector("text=Viewing (read-only)")
        text = w.inner_text("main")
        assert "9000000011" not in text and "9000000012" not in text and "applicant" not in text.lower(), text
        shot(w, "viewer-no-applicant-data-leaked")
    step("viewer code shows read-only summary, no applicant data (private-data exposure)", s13)

    b.close()

print("\nSCREENSHOTS", len(log))
print("PROBLEMS", json.dumps(problems, indent=1))
if problems:
    sys.exit(1)
