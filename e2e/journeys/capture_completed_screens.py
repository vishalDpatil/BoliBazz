"""Recapture steady-state views from a completed rehearsal."""
import json
import os
from pathlib import Path
from urllib.parse import quote
from uuid import uuid4
from module7_rehearsal import BASE, api_req, sign_in_organizer, sync_playwright
from rehearsal_screens import capture

result = json.loads(Path(os.environ["REHEARSAL_RESULT"]).read_text())
tid = result["tid"]
code = result["viewerCode"]
viewer = f"/v/{code}"
with sync_playwright() as playwright:
    browser, context, _ = sign_in_organizer(playwright)
    fixtures = api_req(context, "GET", f"/api/v1/viewer/{code}/fixtures")["matches"]
    final = next(match for match in fixtures if match["slotLabel"] == "Final")
    team = api_req(context, "GET", f"/api/v1/viewer/{code}/squads")[0]
    team_path = viewer + "/squads/" + quote(team["teamName"], safe="")
    player_path = team_path + "/players/" + team["members"][0]["shareCardPath"].rsplit("/", 1)[-1]
    for screen, path, target in [
        (1, "/v", "h1"), (4, player_path, "h2:text-is('Squad details')"), (5, viewer, "h1"),
        (6, viewer + "/fixtures", ".mc-fixture-item"),
        (8, viewer + "/matches/" + final["id"] + "/commentary", "h1:text-is('Match commentary')"),
        (9, viewer + "/squads", ".sq-card"),
        (10, team_path, ".teamlist"), (11, viewer + "/standings", "table"),
        (12, viewer + "/leaderboards", "table"), (13, "/", "h1"),
        (15, f"/t/{tid}/setup", "h1"), (16, f"/t/{tid}/applicants", ".applicant-pool"),
        (35, viewer + "/matches/" + final["id"], ".official-result"),
        (36, viewer + "/awards", ".mc-champions-wall"),
    ]:
        requested = os.environ.get("CAPTURE_ONLY")
        if requested and screen not in {int(value) for value in requested.split(",")}:
            continue
        def prepare(page):
            page.locator(target).first.wait_for()
        capture(context, BASE, screen, path, prepare)
    if os.environ.get("CAPTURE_KNOCKOUT") == "yes":
        knockout = api_req(context, "POST", "/api/v1/tournaments", {"name": f"Knockout screen review {uuid4().hex[:6]}"})
        path = f"/api/v1/tournaments/{knockout['id']}"
        config = api_req(context, "GET", path + "/rules")
        rules = {**config["rules"], "format": "KNOCKOUT", "teamCount": 6}
        api_req(context, "PUT", path + "/rules", rules, {"If-Match": str(config["version"])})
        api_req(context, "POST", path + "/fixtures/regenerate", {})
        knockout_code = api_req(context, "GET", path + "/access")["viewerCode"]
        capture(context, BASE, 34, f"/v/{knockout_code}/fixtures",
                lambda page: page.get_by_role("region", name="Playoff bracket").scroll_into_view_if_needed())
    browser.close()
