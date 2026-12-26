"""Run the production-readiness browser journey on a disposable loopback instance."""

import json
import os
import re
import time
from contextlib import contextmanager
from html import escape
from pathlib import Path
from urllib.parse import urlsplit
from uuid import uuid4

from playwright.sync_api import expect, sync_playwright


BASE = os.environ["BASE"].rstrip("/")
OUT = Path(os.environ.get("READINESS_BROWSER_OUT", "e2e/artifacts/readiness-lifecycle"))
PHOTO = Path(__file__).resolve().parents[2] / "app/src/test/resources/images/rotated-phone.jpg"
TEAMS = [("Amber Aces", "AMB"), ("Blue Blazers", "BLU"), ("Copper Chargers", "COP"),
         ("Forest Falcons", "FOR"), ("Indigo Icons", "IND"), ("Silver Strikers", "SIL")]
ROLES = ("BATSMAN", "BOWLER", "ALL_ROUNDER")
CONFIRMATION = "The organizer will confirm your payment"


def button(scope, name):
    return scope.get_by_role("button", name=name, exact=True)


class Journey:
    def __init__(self, browser):
        self.browser = browser
        self.pages = {}
        self.traced = []
        self.results = []
        self.matches = []
        self.errors = []
        self.downloads = []
        self.run_id = uuid4().hex[:8]
        self.tournament = f"Browser Readiness Cup {self.run_id}"

    def page(self, role, viewport=None, record=True):
        options = {"viewport": viewport or {"width": 1440, "height": 900}}
        if record:
            options.update(record_video_dir=OUT / "videos", record_video_size={"width": 720, "height": 450})
        context = self.browser.new_context(**options)
        page = context.new_page()
        page.set_default_timeout(8000)
        page.on("pageerror", lambda error: self.errors.append({"role": role, "error": str(error)}))
        self.pages[role] = page
        return page

    def trace(self, page):
        page.context.tracing.start(screenshots=True, snapshots=True, sources=False)
        self.traced.append(page)

    @contextmanager
    def step(self, title):
        start = time.monotonic()
        row = {"scenario": title, "status": "PASS"}
        try:
            yield
        except Exception as exc:
            row.update(status="FAIL", details=str(exc))
            for role, page in self.pages.items():
                if role != "admin" and not page.is_closed():
                    try:
                        page.screenshot(path=OUT / f"failure-{role}.png", timeout=3000)
                    except Exception as screenshot_error:
                        row.setdefault("captureErrors", []).append(str(screenshot_error))
            raise
        finally:
            row["seconds"] = round(time.monotonic() - start, 2)
            self.results.append(row)
            self.report()
            print(row["status"], title, row["seconds"], flush=True)

    def report(self):
        data = {"tournament": self.tournament, "tournamentId": getattr(self, "tid", None),
                "viewerCode": getattr(self, "viewer_code", None), "scenarios": self.results,
                "officialMatches": self.matches, "downloads": self.downloads, "pageErrors": self.errors}
        (OUT / "results.json").write_text(json.dumps(data, indent=2, ensure_ascii=False), encoding="utf-8")
        rows = "".join(
            f"<tr><td>{escape(row['scenario'])}</td><td>{row['status']}</td><td>{row['seconds']}</td>"
            f"<td><pre>{escape(row.get('details', ''))}</pre></td></tr>" for row in self.results
        )
        links = "".join(f'<li><a href="{escape(name)}">{escape(name)}</a></li>' for name in self.downloads)
        files = '<a href="results.json">Structured results and match list</a>'
        (OUT / "index.html").write_text(
            "<!doctype html><html lang='en'><meta charset='utf-8'><title>Playwright lifecycle report</title>"
            "<style>body{font:1rem system-ui;margin:2rem;line-height:1.4}table{border-collapse:collapse}"
            "th,td{border:1px solid #aaa;padding:.5rem;text-align:left}pre{white-space:pre-wrap}</style>"
            f"<h1>Playwright lifecycle report</h1><p>{escape(self.tournament)}</p>"
            "<table><thead><tr><th>Scenario</th><th>Result</th><th>Seconds</th><th>Details</th></tr></thead>"
            f"<tbody>{rows}</tbody></table><p>{files}</p><ul>{links}</ul></html>", encoding="utf-8",
        )

    def close(self):
        failed = any(row["status"] == "FAIL" for row in self.results)
        for page in self.traced:
            role = next(role for role, tracked in self.pages.items() if tracked is page)
            page.context.tracing.stop(path=OUT / f"failure-{role}-trace.zip" if failed else None)
        for page in self.pages.values():
            video = page.video
            page.context.close()
            if video and not failed:
                video.delete()
        self.report()

    def goto(self, page, path):
        page.goto(BASE + path, wait_until="domcontentloaded")

    def mutate(self, page, path, action, status=200, method="POST"):
        """Observe the result of a UI action without creating any direct HTTP writes."""
        with page.expect_response(
            lambda response: path in urlsplit(response.url).path and response.request.method == method
        ) as observed:
            action()
        response = observed.value
        assert response.status == status, f"{method} {path} returned {response.status}: {response.text()[:500]}"
        return response.json()

    def get(self, page, path):
        response = page.context.request.get(BASE + path)
        assert response.ok, f"GET {path} returned {response.status}: {response.text()[:500]}"
        return response.json()

    def login(self, page, username, password, scorer=False):
        self.goto(page, "/login")
        if scorer:
            button(page, "I'm a scorer").click()
        page.locator("#username").fill(username)
        page.locator("#password").fill(password)
        page.locator("button[type=submit]").click()

    def set_initial_password(self, page, initial, password):
        page.wait_for_url("**/change-password")
        page.locator("#current").fill(initial)
        page.locator("#next").fill(password)
        page.locator("#confirm-pw").fill(password)
        page.locator("button[type=submit]").click()

    def AC_ACC_11_AC_ACC_12_admin_invites_organizer(self):
        admin = self.page("admin", record=False)
        initial = os.environ["BOLIBAZZ_AUDIT_INITIAL_PASSWORD"]
        password = os.environ.get("BOLIBAZZ_AUDIT_PASSWORD", initial)
        self.login(admin, os.environ.get("BOLIBAZZ_AUDIT_USERNAME", "admin"), password)
        admin.wait_for_url(re.compile(r"/(?:change-password|admin)$"))
        if urlsplit(admin.url).path == "/change-password":
            self.set_initial_password(admin, password, os.environ["BOLIBAZZ_AUDIT_CHANGED_PASSWORD"])
        expect(admin.get_by_role("heading", name="Organizers")).to_be_visible()
        assert admin.get_by_role("button", name="Create tournament").count() == 0
        username = "browser" + self.run_id
        admin.locator("#ou").fill(username)
        admin.locator("#od").fill("Browser QA Organizer")
        button(admin, "Create organizer & get setup link").click()
        setup_url = admin.get_by_role("textbox", name="One-time setup URL")
        expect(setup_url).to_be_visible()
        organizer = self.page("organizer", record=False)
        organizer.goto(setup_url.input_value())
        organizer_password = os.environ["READINESS_ORGANIZER_PASSWORD"]
        organizer.locator("#new-pw").fill(organizer_password)
        organizer.locator("#confirm-pw").fill(organizer_password)
        organizer.locator("button[type=submit]").click()
        organizer.wait_for_url("**/login")
        self.login(organizer, username, organizer_password)
        expect(organizer.get_by_role("heading", name="Active tournaments")).to_be_visible()
        self.trace(organizer)
        self.organizer = organizer

    def rule(self, name, value):
        field = self.organizer.locator(f"#f-{name}")
        field.wait_for(state="attached")
        for detail in field.locator("xpath=ancestor::details").all():
            if detail.get_attribute("open") is None:
                detail.locator(":scope > summary").click()
        if isinstance(value, int):
            field.fill(str(value))
        else:
            field.select_option(value)

    def create_tournament(self, name):
        self.goto(self.organizer, "/")
        self.organizer.locator("#tname").fill(name)
        button(self.organizer, "Create tournament").click()
        self.organizer.wait_for_url("**/setup")
        expect(self.organizer.get_by_role("heading", name=name, exact=True).first).to_be_visible()
        return urlsplit(self.organizer.url).path.split("/")[2]

    def configure_tournament(self):
        self.tid = self.create_tournament(self.tournament)
        self.organizer_path = f"/t/{self.tid}"
        self.api_path = f"/api/v1/tournaments/{self.tid}"
        settings = {"format": "LEAGUE_PLAYOFFS", "roundRobin": "SINGLE", "playoffFormat": "TOP2",
                    "teamCount": 6, "squadSize": 8, "playingSide": 6, "oversPerSide": 2,
                    "batMin": 1, "batMax": 4, "bowlMin": 1, "bowlMax": 4, "arMin": 1, "arMax": 4,
                    "purse": 5000, "basePrice": 100, "minIncrement": 50,
                    "registrationFeeInr": 300, "photoRequired": "yes", "freeHit": "yes",
                    "requireOrganizerResultApproval": "yes", "bowlingPatternType": "FRESH_EVERY_OVER"}
        for name, value in settings.items():
            self.rule(name, value)
        button(self.organizer, "Save settings").click()
        expect(self.organizer.get_by_role("status").filter(has_text="Settings saved.").first).to_be_visible()
        rules = self.get(self.organizer, self.api_path + "/rules")["rules"]
        assert rules["teamCount"] * rules["squadSize"] == 48

        self.goto(self.organizer, self.organizer_path + "/teams")
        for index, (name, code) in enumerate(TEAMS, 1):
            name_field = self.organizer.get_by_label(f"Team {index} name", exact=True)
            card = name_field.locator("xpath=ancestor::li")
            name_field.fill(name)
            card.get_by_label("Code", exact=True).fill(code)
            button(card, "Save").click()
            expect(card.get_by_text("✓ Saved")).to_be_visible()
            card.locator("input[type=file]").set_input_files(PHOTO)
            expect(button(card, "Remove logo")).to_be_visible()
        self.organizer.screenshot(path=OUT / "teams-and-logos.png")

    def AC_REG_01_register_pool_through_player_and_helper_forms(self):
        self.goto(self.organizer, self.organizer_path + "/access")
        registration = self.organizer.locator("h2:has-text('Registration link') + p + p")
        expect(registration).to_be_visible()
        self.registration_path = urlsplit(registration.inner_text()).path
        self.viewer_code = self.organizer.locator(".code").first.inner_text().strip()
        self.viewer_path = f"/v/{self.viewer_code}"
        player = self.page("player", {"width": 390, "height": 844})
        self.trace(player)
        for index in range(1, 51):
            self.register(player, index)
            if index in (1, 16, 32, 48):
                print(f"Registered approved-pool candidate {index}/48 through the browser", flush=True)
        self.register(player, 1, duplicate=True)

    def register(self, player, index, duplicate=False):
        self.goto(player, self.registration_path)
        player.locator("#reg-name").fill(f"QA Player {index:02d}")
        player.locator("#reg-phone").fill(f"9800267{index:03d}")
        submit = button(player, "Submit application")
        photo = player.locator("#reg-photo")
        if index == 1 and not duplicate:
            assert photo.evaluate("input => input.validity.valueMissing")
            photo.set_input_files(PHOTO)
            submit.click()
            expect(player.get_by_role("alert")).to_have_text("Declare batting, bowling, or both.")
        if index <= 16 or index >= 33:
            player.get_by_role("checkbox", name="Batting").check()
        if index >= 17:
            player.get_by_role("checkbox", name="Bowling").check()
        photo.set_input_files(PHOTO)
        if index % 2 == 0:
            player.locator("#reg-who").select_option("HELPER")
        self.mutate(player, "/api/v1/register/", submit.click, 409 if duplicate else 201)
        if duplicate:
            expect(player.get_by_role("alert")).to_contain_text("already registered")
        else:
            expect(player.get_by_text(CONFIRMATION, exact=False)).to_be_visible()

    def AC_APP_03_verify_cash_reject_and_fill_pool(self):
        organizer = self.organizer
        self.goto(organizer, self.organizer_path + "/applicants")
        rows = organizer.locator(".applicant-list > li")
        expect(rows).to_have_count(50)
        rejected = rows.filter(has_text="QA Player 49")
        button(rejected, "+").click()
        button(rejected, "Reject").click()
        expect(rejected.get_by_text("Rejected", exact=True)).to_be_visible()
        for index in range(1, 49):
            row = rows.filter(has_text=f"QA Player {index:02d}")
            button(row, "+").click()
            button(row, "Mark payment verified").click()
            role = "BATSMAN" if index <= 16 else "BOWLER" if index <= 32 else "ALL_ROUNDER"
            row.get_by_label("Approve as").select_option(role)
            button(row, "Approve").click()
            expect(row.locator(".status-pill").filter(has_text=re.compile("^Approved$"))).to_be_visible()
        expect(organizer.get_by_label("Approval pool")).to_contain_text("48 of 48 places filled")
        surplus = rows.filter(has_text="QA Player 50")
        button(surplus, "+").click()
        button(surplus, "Mark payment verified").click()
        button(surplus, "Approve").click()
        expect(surplus.get_by_role("alert")).to_contain_text(re.compile("full|48", re.I))
        button(surplus, "Release (refund)").click()
        expect(surplus.get_by_text("Released", exact=True)).to_be_visible()
        organizer.screenshot(path=OUT / "approved-pool.png")

    def AC_ACC_07_complete_two_round_auction(self):
        organizer = self.organizer
        viewer = self.page("viewer", {"width": 820, "height": 1180})
        self.trace(viewer)
        self.viewer = viewer
        self.goto(viewer, self.viewer_path + "/auction")
        expect(viewer.get_by_role("heading", name="Auction has not started")).to_be_visible()
        self.goto(organizer, self.organizer_path + "/auction")
        state = self.mutate(organizer, "/auction/start", button(organizer, "Start auction").click)
        passed = dict.fromkeys(ROLES, 0)
        saw_bid_block = False
        saw_round_two = False
        viewed_bid = False
        for _ in range(120):
            if state["status"] == "FINISHED":
                break
            lot = state["lot"]
            if not lot:
                state = self.mutate(organizer, "/auction/next", button(organizer, "Next player").click)
                continue

            saw_round_two |= state["round"] == 2
            name = lot["name"]
            expect(organizer.locator(".lot-stage .lot-name")).to_have_text(name)
            path = f"/auction/lots/{lot['lotId']}"
            if state["round"] == 1 and passed[lot["role"]] < 2:
                passed[lot["role"]] += 1
                close = button(organizer, "Pass (no bid)")
            elif state["round"] == 2:
                close = button(organizer, "Pass (no bid)")
            else:
                eligible = [team for team in state["teams"] if not team.get("blockedCode")]
                assert eligible, f"No eligible bidder for {name}"
                blocked = [team for team in state["teams"] if team.get("blockedCode")]
                if blocked and not saw_bid_block:
                    expect(organizer.locator(".tap-tile").filter(has_text=blocked[0]["name"])).to_be_disabled()
                    saw_bid_block = True
                team = eligible[0]
                tile = organizer.locator(".tap-tile").filter(has_text=team["name"])
                if not viewed_bid:
                    expect(viewer.locator(".lot-stage .lot-name")).to_have_text(name, timeout=20000)
                    organizer.reload(wait_until="domcontentloaded")
                    expect(organizer.locator(".lot-stage .lot-name")).to_have_text(name)
                bid = self.mutate(organizer, path + "/bids", tile.click, 201)
                assert bid["lot"]["highestBid"]["amount"] == lot["nextValidBid"]
                assert bid["lot"]["nextValidBid"] == lot["nextValidBid"] + 50
                if not viewed_bid:
                    expect(viewer.locator(".bid-team")).to_have_text(team["name"], timeout=20000)
                    expect(viewer.locator(".bid-amount")).to_contain_text(str(lot["nextValidBid"]))
                    viewer.screenshot(path=OUT / "viewer-live-auction.png")
                    viewed_bid = True
                button(organizer, "Mark sold").click()
                close = button(organizer, "Confirm sold")

            response = self.mutate(organizer, path + "/close", close.click)
            state = response["state"]

        assert state["status"] == "FINISHED", state["status"]
        assert sum(passed.values()) == 6 and saw_round_two
        self.verify_squads()
        if not saw_bid_block:
            self.results.append({"scenario": "Disabled bidding tile for an ineligible team",
                                 "status": "UNOBSERVED", "seconds": 0})
        expect(viewer.get_by_role("heading", name="Auction finished")).to_be_visible(timeout=20000)
        organizer.screenshot(path=OUT / "auction-finished.png")

    def verify_squads(self):
        state = self.get(self.organizer, self.api_path + "/auction")
        assert state["status"] == "FINISHED" and state["round"] == 2
        squads = self.get(self.organizer, self.api_path + "/squads")
        assert len(squads) == 6
        members = [member for squad in squads for member in squad["members"]]
        assert len(members) == 48
        assert len({member["name"] for member in members}) == 48
        for squad in squads:
            assert len(squad["members"]) == 8
            for role in ROLES:
                assert 1 <= sum(member["role"] == role for member in squad["members"]) <= 4
            team = next(team for team in state["teams"] if team["teamId"] == squad["teamId"])
            assert team["pointsLeft"] == 5000 - sum(member["price"] for member in squad["members"])
        automatic_count = sum(member["acquiredVia"] == "AUTOMATIC" for member in members)
        assert automatic_count == 6
        self.results.append({"scenario": f"Auction sales: {48 - automatic_count} manual, {automatic_count} automatic",
                             "status": "PASS", "seconds": 0})

    def create_approved_scorer(self):
        organizer = self.organizer
        self.goto(organizer, self.organizer_path + "/access")
        scorer = self.page("scorer", {"width": 430, "height": 900}, record=False)
        existing = self.get(organizer, self.api_path + "/access").get("scorer")
        password = os.environ["READINESS_SCORER_PASSWORD"]
        if existing:
            self.login(scorer, existing["username"], password, scorer=True)
        else:
            button(organizer, "Create scorer login").click()
            credentials = organizer.get_by_role("dialog", name="Temporary password")
            expect(credentials).to_be_visible()
            username = credentials.locator("strong").inner_text()
            initial = credentials.locator(".code").inner_text()
            button(credentials, "Done").click()
            self.login(scorer, username, initial, scorer=True)
            self.set_initial_password(scorer, initial, password)
        expect(scorer.get_by_role("heading", name=self.tournament)).to_be_visible()
        self.trace(scorer)
        self.scorer = scorer

    def AC_FIX_01_score_every_scheduled_match(self):
        self.goto(self.organizer, self.organizer_path + "/fixtures")
        self.ensure_fixture_list(self.tid)
        expect(self.organizer.get_by_text(re.compile(r"16 fixtures"))).to_be_visible()
        fixtures = self.get(self.organizer, self.api_path + "/fixtures")
        league = [match for match in fixtures if match["stage"] == "LEAGUE"]
        assert len(league) == 15, len(league)
        assert len({frozenset([m["homeTeam"]["name"], m["awayTeam"]["name"]]) for m in league}) == 15
        for index, match in enumerate(league):
            self.score(match, detailed=index == 0, tie=index == 1)
            if index == 7:
                self.goto(self.viewer, self.viewer_path + "/standings")
                expect(self.viewer.get_by_text(re.compile("In contention|Qualified|Eliminated", re.I)).first).to_be_visible()
        official_league = self.get(self.organizer, self.api_path + "/fixtures")
        final = next(match for match in official_league if match["slotLabel"] == "Final")
        assert final["homeTeam"] and final["awayTeam"], "Official results did not populate the final"
        self.score(final)
        matches = self.get(self.organizer, self.api_path + "/fixtures")
        assert len(matches) == 16
        assert all(match["status"] == "OFFICIAL" for match in matches)

    def ensure_fixture_list(self, tid):
        fixtures = self.get(self.organizer, f"/api/v1/tournaments/{tid}/fixtures")
        if fixtures:
            return
        expect(self.organizer.get_by_text("No fixtures yet.", exact=False)).to_be_visible()
        self.organizer.screenshot(path=OUT / f"fixtures-missing-after-setup-{tid}.png")
        self.results.append({"scenario": "AC-FIX-01 automatic fixture generation after setup", "status": "FAIL",
                             "details": "The Fixtures screen was empty after setup; the visible Regenerate action was used to proceed.",
                             "seconds": 0})
        button(self.organizer, "Regenerate fixtures").click()
        self.mutate(self.organizer, "/fixtures/regenerate", button(self.organizer, "Regenerate").click)

    def score(self, match, detailed=False, tie=False):
        scorer, organizer, viewer = self.scorer, self.organizer, self.viewer
        match_id = match["id"]
        home, away = (match[side + "Team"] for side in ("home", "away"))
        with self.step(f"Score match {match['matchOrder']}: {home['name']} vs {away['name']}"):
            for team in (home, away):
                self.goto(scorer, f"/scorer/fixtures/{match_id}/lineup/{team['teamId']}")
                button(scorer, "Confirm lineup").click()
                expect(scorer.get_by_role("heading", name="Lineup submitted")).to_be_visible()
            scorer.get_by_role("link", name="Start pre-match setup").click()
            toss = scorer.get_by_role("group", name="Toss winner")
            target_winner = min((home["name"], away["name"]), key=[t[0] for t in TEAMS].index)
            batting_first = home if target_winner == away["name"] else away
            button(toss, batting_first["name"]).click()
            self.mutate(scorer, "/toss", button(scorer, "Record toss").click)
            opener = self.crease(scorer)
            if detailed:
                self.goto(viewer, f"{self.viewer_path}/matches/{match_id}")
                expect(viewer.get_by_text("Live scorecard", exact=False).first).to_be_visible()
                self.detailed_innings(scorer, viewer, opener)
            else:
                self.ball(scorer, "Dot")
            self.mutate(scorer, "/end-innings", button(scorer, "End innings 1").click)
            self.crease(scorer)
            if tie:
                for _ in range(12):
                    self.select_next_bowler_if_needed(scorer)
                    self.ball(scorer, "Dot")
            else:
                for _ in range(6):
                    result = self.ball(scorer, "4 Boundary")
                    if result["score"]["runs"] >= result["target"]:
                        break
                expect(scorer.get_by_text("Target reached!", exact=True)).to_be_visible()
            button(scorer, "Submit scorecard").first.click()
            expect(scorer.get_by_text("Awaiting organizer confirmation.", exact=True)).to_be_visible()
            self.goto(organizer, f"{self.organizer_path}/matches/{match_id}/corrections")
            self.mutate(organizer, "/confirm", button(organizer, "Confirm Official result").click)
            fixtures = self.get(organizer, self.api_path + "/fixtures")
            official = next(item for item in fixtures if item["id"] == match_id)
            assert official["status"] == "OFFICIAL"
            winner = official["winnerTeam"]
            assert winner is None if tie else winner["name"] == target_winner, official
            self.matches.append({"number": match["matchOrder"], "stage": match["stage"], "id": match_id,
                                 "home": home["name"], "away": away["name"],
                                 "winner": winner["name"] if winner else None})

    def crease(self, page):
        opener = page.get_by_role("dialog", name="Opening crease setup")
        expect(opener).to_be_visible()
        page.locator("#setup-striker").select_option(index=1)
        page.locator("#setup-non-striker").select_option(index=1)
        bowler = page.locator("#setup-bowler option").nth(1).inner_text()
        page.locator("#setup-bowler").select_option(index=1)
        expect(opener).to_be_hidden()
        return bowler

    def ball(self, scorer, control, chip=None):
        if chip:
            button(scorer, control).click()
            pad = scorer.get_by_role("dialog", name=control)
            action = pad.get_by_role("button", name=chip).click
        else:
            action = button(scorer, control).click
        result = self.mutate(scorer, "/balls", action)
        return result

    def select_next_bowler_if_needed(self, scorer):
        dialog = scorer.get_by_role("dialog", name="Select next bowler")
        if dialog.is_visible():
            expect(dialog.get_by_role("button", name=re.compile(r"last over")).first).to_be_disabled()
            dialog.locator("button:enabled").first.click()

    def resume_after_auction(self, source):
        data = json.loads(Path(source).read_text(encoding="utf-8"))
        self.tournament = data["tournament"]
        self.tid = data["tournamentId"]
        self.viewer_code = data["viewerCode"]
        self.viewer_path = f"/v/{self.viewer_code}"
        self.organizer_path = f"/t/{self.tid}"
        self.api_path = f"/api/v1/tournaments/{self.tid}"
        self.results = data["scenarios"]
        self.matches = data["officialMatches"]
        self.organizer = self.page("organizer", record=False)
        username = "browser" + self.tournament.split()[-1]
        self.login(self.organizer, username, os.environ["READINESS_ORGANIZER_PASSWORD"])
        expect(self.organizer.get_by_role("heading", name="Active tournaments")).to_be_visible()
        self.trace(self.organizer)
        self.viewer = self.page("viewer", {"width": 820, "height": 1180})
        self.trace(self.viewer)

    def detailed_innings(self, scorer, viewer, opening_bowler):
        match_score = scorer.locator(".mc-score-hero")
        assert scorer.get_by_role("button", name="6", exact=True).count() == 0
        result = self.ball(scorer, "Dot")
        striker = result["striker"]
        assert result["score"]["legalBalls"] == 1
        result = self.ball(scorer, "1D")
        assert result["striker"] == striker and result["score"]["runs"] == 1
        result = self.ball(scorer, "2D")
        assert result["striker"] == striker and result["score"]["runs"] == 3
        result = self.ball(scorer, "Run (1-4)", re.compile(r"^1 .*swap strike"))
        assert result["striker"] != striker
        result = self.ball(scorer, "No-ball", re.compile(r"^NB .*1 total"))
        assert result["freeHitPending"] and result["score"]["legalBalls"] == 4
        result = self.ball(scorer, "Wide", re.compile(r"^WD \+1 .*2 total"))
        assert result["freeHitPending"] and result["score"]["legalBalls"] == 4
        result = self.ball(scorer, "Box Out")
        assert not result["freeHitPending"] and result["score"]["wickets"] == 0
        result = self.ball(scorer, "4 Boundary")
        assert result["score"]["legalBalls"] == 6
        new_bowler = scorer.get_by_role("dialog", name="Select next bowler")
        expect(new_bowler.get_by_role("button", name=f"{opening_bowler} (last over)")).to_be_disabled()
        self.select_next_bowler_if_needed(scorer)
        self.ball(scorer, "Wide", re.compile(r"^WD .*1 total"))
        self.ball(scorer, "Wide", re.compile(r"^WD .*1 total"))
        expect(match_score).to_contain_text("13/0")
        expect(viewer.get_by_text(re.compile(r"\b13/0\b")).first).to_be_visible(timeout=20000)
        viewer.screenshot(path=OUT / "viewer-live-scoring.png")
        button(scorer, "Suspend").click()
        expect(scorer.get_by_text("Match suspended", exact=False).first).to_be_visible()
        scorer.reload(wait_until="domcontentloaded")
        button(scorer, "Resume").click()
        expect(match_score).to_contain_text("13/0")

    def verify_results_exports_and_persistence(self):
        viewer, organizer = self.viewer, self.organizer
        self.goto(viewer, self.viewer_path + "/fixtures")
        final = self.matches[-1]
        champions = viewer.get_by_role("region", name="Tournament Champions Wall")
        expect(champions).to_contain_text(final["winner"])
        viewer.reload(wait_until="domcontentloaded")
        expect(champions).to_contain_text(final["winner"])
        viewer.screenshot(path=OUT / "public-champion.png")

        self.goto(viewer, self.viewer_path + "/standings")
        table = viewer.get_by_role("table").first
        expect(table).to_be_visible()
        expect(table.get_by_text("NRR", exact=False).first).to_be_visible()
        for name, _ in TEAMS:
            expect(table.get_by_text(name, exact=True).first).to_be_visible()
        viewer.screenshot(path=OUT / "public-standings.png")

        self.goto(viewer, self.viewer_path + "/leaderboards")
        for heading in ("Most runs", "Most wickets", "MVP"):
            expect(viewer.get_by_text(heading, exact=True).first).to_be_visible()
        assert "QA Player" in viewer.locator("main").inner_text()
        self.goto(viewer, self.viewer_path + "/exports")
        self.download(viewer, viewer.get_by_role("link", name="Download squads PDF"), "public-squads.pdf", b"%PDF")
        self.download(viewer, viewer.get_by_role("link", name="Team card PNG").first, "public-team.png", b"\x89PNG")
        assert viewer.get_by_role("link", name=re.compile(r"Excel|\.xlsx")).count() == 0

        self.goto(organizer, self.organizer_path + "/auction-history")
        expect(organizer.get_by_role("heading", name="Auction Event Log")).to_be_visible()
        self.goto(organizer, self.organizer_path + "/exports")
        workbook = organizer.get_by_role("link", name="Download Excel workbook (.xlsx)")
        self.download(organizer, workbook, "organizer-auction.xlsx", b"PK")
        assert "9800267001" not in viewer.locator("main").inner_text()

    def download(self, page, link, filename, magic):
        with page.expect_download() as observed:
            link.click()
        download = observed.value
        download.save_as(OUT / filename)
        with (OUT / filename).open("rb") as downloaded:
            assert downloaded.read(len(magic)) == magic, f"Invalid file downloaded for {filename}"
        self.downloads.append(filename)

    def AC_FIX_01_AC_FIX_02_compare_schedule_formats(self):
        options = [("LEAGUE", "SINGLE", None, 15), ("LEAGUE", "DOUBLE", None, 30),
                   ("KNOCKOUT", None, None, 5), ("LEAGUE_PLAYOFFS", "SINGLE", "TOP2", 16),
                   ("LEAGUE_PLAYOFFS", "SINGLE", "TOP4", 18), ("LEAGUE_PLAYOFFS", "SINGLE", "IPL", 19)]
        for kind, robin, playoff, count in options:
            label = " ".join(value for value in (kind, robin, playoff) if value)
            with self.step(f"Six-team fixture shape {label}"):
                tid = self.create_tournament(f"QA {label} {self.run_id}")
                self.rule("format", kind)
                if robin:
                    self.rule("roundRobin", robin)
                if playoff:
                    self.rule("playoffFormat", playoff)
                save = button(self.organizer, "Save settings")
                if save.is_enabled():
                    save.click()
                    expect(self.organizer.get_by_role("status").filter(has_text="Settings saved.").first).to_be_visible()
                self.goto(self.organizer, f"/t/{tid}/fixtures")
                self.ensure_fixture_list(tid)
                expect(self.organizer.locator(".mc-fixture-item").first).to_be_visible()
                fixtures = self.get(self.organizer, f"/api/v1/tournaments/{tid}/fixtures")
                assert len([match for match in fixtures if not match["bye"]]) == count
                if kind == "KNOCKOUT":
                    assert len([match for match in fixtures if match["bye"]]) == 1
                if robin:
                    league = [match for match in fixtures if match["stage"] == "LEAGUE"]
                    assert len(league) == (30 if robin == "DOUBLE" else 15)
                    assert len({match["round"] for match in league}) == (10 if robin == "DOUBLE" else 5)
                self.organizer.screenshot(path=OUT / f"schedule-{label.lower().replace(' ', '-')}.png")


def main():
    if urlsplit(BASE).hostname not in {"127.0.0.1", "localhost", "::1"} or os.environ.get("READINESS_DISPOSABLE") != "yes":
        raise SystemExit("Set BASE to the disposable loopback server and READINESS_DISPOSABLE=yes.")
    OUT.mkdir(parents=True, exist_ok=True)
    with sync_playwright() as playwright:
        browser = playwright.chromium.launch()
        journey = Journey(browser)
        try:
            source = os.environ.get("READINESS_RESUME_AFTER_AUCTION")
            if source:
                journey.resume_after_auction(source)
                methods = [journey.verify_squads, journey.create_approved_scorer,
                           journey.AC_FIX_01_score_every_scheduled_match, journey.verify_results_exports_and_persistence]
            elif os.environ.get("READINESS_FORMATS_ONLY") == "yes":
                methods = [journey.AC_ACC_11_AC_ACC_12_admin_invites_organizer,
                           journey.AC_FIX_01_AC_FIX_02_compare_schedule_formats]
            else:
                methods = [journey.AC_ACC_11_AC_ACC_12_admin_invites_organizer]
                methods.extend((journey.configure_tournament, journey.AC_REG_01_register_pool_through_player_and_helper_forms,
                                journey.AC_APP_03_verify_cash_reject_and_fill_pool, journey.AC_ACC_07_complete_two_round_auction,
                                journey.create_approved_scorer, journey.AC_FIX_01_score_every_scheduled_match,
                                journey.verify_results_exports_and_persistence,
                                journey.AC_FIX_01_AC_FIX_02_compare_schedule_formats))
            for method in methods:
                with journey.step(method.__name__):
                    method()
        finally:
            journey.close()
            browser.close()


if __name__ == "__main__":
    main()
