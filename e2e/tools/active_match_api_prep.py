"""Prepare an isolated active-match rehearsal through the local HTTP API."""
import json
import os
import time
import uuid

import requests

BASE = os.environ.get("BASE", "http://127.0.0.1:8080")
session = requests.Session()


def call(method, path, body=None, headers=None, client=None):
    client = client or session
    hdrs = {"Accept": "application/json"}
    token = client.cookies.get("XSRF-TOKEN", "")
    if method != "GET" and token:
        hdrs["X-XSRF-TOKEN"] = token
    if method == "POST":
        hdrs["Idempotency-Key"] = str(uuid.uuid4())
    if headers:
        hdrs.update(headers)
    response = client.request(method, BASE + path, json=body, headers=hdrs, timeout=30)
    if not response.ok:
        raise RuntimeError(f"{method} {path} -> {response.status_code}: {response.text[:500]}")
    return response.json() if response.text else None


session.get(BASE + "/", timeout=30)
call("POST", "/api/v1/auth/login", {
    "username": os.environ.get("BOLIBAZZ_AUDIT_USERNAME", "admin"),
    "password": os.environ["BOLIBAZZ_AUDIT_PASSWORD"],
})

name = "Active Scorer Rehearsal " + time.strftime("%Y%m%d-%H%M%S")
tournament = call("POST", "/api/v1/tournaments", {"name": name})
tid = tournament["id"]

rules_view = call("GET", f"/api/v1/tournaments/{tid}/rules")
rules = rules_view["rules"]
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
call("PUT", f"/api/v1/tournaments/{tid}/rules", rules,
     {"If-Match": str(rules_view["version"])})

teams = call("GET", f"/api/v1/tournaments/{tid}/teams")
for team, values in zip(teams, [("Strikers", "STR"), ("Kings", "KNG"), ("Titans", "TIT")]):
    call("PATCH", f"/api/v1/tournaments/{tid}/teams/{team['id']}",
         {"name": values[0], "shortCode": values[1]},
         {"If-Match": str(team["version"])})

access = call("GET", f"/api/v1/tournaments/{tid}/access")
registration_token = access["registrationUrl"].rstrip("/").split("/")[-1]
for index in range(6):
    while True:
        applicant_session = requests.Session()
        applicant_session.get(BASE + "/", timeout=30)
        response = applicant_session.post(
            BASE + f"/api/v1/register/{registration_token}",
            files={
                "name": (None, f"Active Player {index + 1}"),
                "phone": (None, f"98100000{index + 1}"),
                "declaredBatting": (None, "true"),
                "declaredBowling": (None, "true"),
                "submittedBy": (None, "SELF"),
            },
            timeout=30,
        )
        if response.status_code != 429:
            break
        print("registration rate limit reached; waiting 61 seconds")
        time.sleep(61)
    if not response.ok:
        raise RuntimeError(f"registration {index + 1}: {response.status_code} {response.text[:300]}")

for applicant in call("GET", f"/api/v1/tournaments/{tid}/applicants"):
    call("POST", f"/api/v1/tournaments/{tid}/applicants/{applicant['id']}/verify-payment", {})
    call("POST", f"/api/v1/tournaments/{tid}/applicants/{applicant['id']}/approve",
         {"role": "BATSMAN"})

auction = call("POST", f"/api/v1/tournaments/{tid}/auction/start", {})
while auction["status"] != "FINISHED":
    if not auction.get("lot"):
        auction = call("POST", f"/api/v1/tournaments/{tid}/auction/next", {},
                       {"If-Match": str(auction["version"])})
        continue
    lot = auction["lot"]
    eligible = [team for team in auction["teams"] if not team.get("blockedCode")]
    buyer = eligible[0]["teamId"]
    bid = call("POST", f"/api/v1/tournaments/{tid}/auction/lots/{lot['lotId']}/bids",
               {"teamId": buyer, "amount": lot["nextValidBid"]},
               {"If-Match": str(auction["version"])})
    closed = call("POST", f"/api/v1/tournaments/{tid}/auction/lots/{lot['lotId']}/close", {},
                  {"If-Match": str(bid["version"])})
    auction = closed["state"]

regenerated = call("POST", f"/api/v1/tournaments/{tid}/fixtures/regenerate", {})
match = regenerated["matches"][0]
home_id = match["homeTeam"]["teamId"]
away_id = match["awayTeam"]["teamId"]
for team_id in (home_id, away_id):
    eligible = call("GET", f"/api/v1/tournaments/{tid}/fixtures/{match['id']}/lineups/{team_id}/eligible-players")
    updated = call("POST", f"/api/v1/tournaments/{tid}/fixtures/{match['id']}/lineups/{team_id}",
                   {"squadMemberIds": [player["squadMemberId"] for player in eligible]},
                   {"If-Match": str(match["version"])})
    match = updated["match"]

scorer = call("POST", f"/api/v1/tournaments/{tid}/access/scorer", {})
print(json.dumps({
    "tid": tid,
    "viewerCode": access["viewerCode"],
    "matchId": match["id"],
    "homeTeamId": home_id,
    "awayTeamId": away_id,
    "scorer": scorer,
}, indent=2))
