"""Exercise scorer ball-entry lifecycle for an already prepared local rehearsal."""
import json
import os
import uuid
import requests

BASE = os.environ.get("BASE", "http://127.0.0.1:8080")
tid = os.environ["ACTIVE_TID"]
match_id = os.environ["ACTIVE_MATCH_ID"]
home_id = os.environ["ACTIVE_HOME_ID"]
away_id = os.environ["ACTIVE_AWAY_ID"]
scorer_user = os.environ["ACTIVE_SCORER_USER"]
scorer_password = os.environ["ACTIVE_SCORER_PASSWORD"]
scorer_new_password = os.environ.get("ACTIVE_SCORER_NEW_PASSWORD", "active scorer rehearsal 2026")
s = requests.Session()


def call(method, path, body=None, headers=None):
    h = {"Accept": "application/json"}
    token = s.cookies.get("XSRF-TOKEN", "")
    if method != "GET" and token:
        h["X-XSRF-TOKEN"] = token
    if method == "POST":
        h["Idempotency-Key"] = str(uuid.uuid4())
    if headers:
        h.update(headers)
    r = s.request(method, BASE + path, json=body, headers=h, timeout=30)
    if not r.ok:
        raise RuntimeError(f"{method} {path} -> {r.status_code}: {r.text[:500]}")
    return r.json() if r.text else None


s.get(BASE + "/", timeout=30)
login = call("POST", "/api/v1/auth/scorer/login", {"username": scorer_user, "password": scorer_password})
if login.get("mustChangePassword"):
    call("POST", "/api/v1/auth/change-password", {
        "currentPassword": scorer_password,
        "newPassword": scorer_new_password,
    })
path = f"/api/v1/scorer/matches/{match_id}/scoring"
state = call("GET", path)
roster = call("GET", path + "/roster")
if len(roster) < 4:
    raise RuntimeError(f"expected four roster entries, got {len(roster)}")

home_players = [entry for entry in roster if entry.get("teamId") == home_id]
away_players = [entry for entry in roster if entry.get("teamId") == away_id]
if len(home_players) < 2 or len(away_players) < 2:
    raise RuntimeError("could not resolve both two-player rosters")
h0, h1 = home_players[0]["squadMemberId"], home_players[1]["squadMemberId"]
a0, a1 = away_players[0]["squadMemberId"], away_players[1]["squadMemberId"]

states = []
if state["status"] != "LIVE":
    state = call("POST", path + "/toss", {"wonByTeamId": home_id, "decision": "BAT"},
                 {"If-Match": str(state["version"])})
    states.append(("toss", state["status"], state["version"]))
    state = call("POST", path + "/suspend", {"reason": "API rehearsal pause"},
                 {"If-Match": str(state["version"])})
    states.append(("suspended", state["status"], state["version"]))
    state = call("POST", path + "/resume", None, {"If-Match": str(state["version"])})
    states.append(("resumed", state["status"], state["version"]))
else:
    states.append(("already-live", state["status"], state["version"]))

ball = {
    "ballNumber": 1,
    "control": "ONE",
    "runs": 1,
    "dismissal": None,
    "dismissedSquadMemberId": None,
    "strikerAfter": h1,
    "nonStrikerAfter": h0,
    "bowlerSquadMemberId": a0,
    "strikerSquadMemberId": h0,
    "nonStrikerSquadMemberId": h1,
}
state = call("POST", path + "/balls", ball)
states.append(("ball", state["status"], state["version"]))

delivery_id = call("GET", path + "/deliveries")[-1]["id"]
correction = call("POST", path + "/corrections", {
    "deliveryId": delivery_id,
    "proposedChange": {"runs": 2},
    "reason": "API rehearsal correction",
})
states.append(("correction", correction.get("status"), None))
print(json.dumps({"states": states, "deliveryId": delivery_id, "scorerRoute": path}, indent=2))
