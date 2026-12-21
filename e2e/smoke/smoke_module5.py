"""Browser-free API smoke test for Module 5 (scoring, corrections, innings 2, and standings).

Uses only Python standard library (`urllib`) so it runs anywhere with zero third-party dependencies.
Exercises: toss -> NO_BALL (free hit) + 1D -> suspend/resume -> correction propose & approve ->
manual end-innings (1 -> 2 with target) -> innings-2 chase -> submit -> confirm -> Official standings ->
public viewer scorecard privacy check.

Run against a running server (e.g. BASE=http://localhost:8095 python e2e/smoke/smoke_module5.py).
"""
import http.cookiejar
import json
import os
import sys
import urllib.parse
import urllib.request
import uuid

BASE = os.environ.get("BASE", "http://localhost:8080")
fails = []


def check(name, cond, detail=""):
    if cond:
        print("PASS", name)
    else:
        fails.append(name)
        print("FAIL", name, detail)


class Client:
    def __init__(self):
        self.cj = http.cookiejar.CookieJar()
        self.opener = urllib.request.build_opener(urllib.request.HTTPCookieProcessor(self.cj))

    def xsrf(self):
        for c in self.cj:
            if c.name == "XSRF-TOKEN":
                return urllib.parse.unquote(c.value)
        return None

    def req(self, method, path, body=None, headers=None):
        hdrs = {"Accept": "application/json"}
        if method != "GET":
            if not self.xsrf():
                try:
                    self.req("GET", "/api/v1/auth/me")
                except RuntimeError:
                    pass
            if self.xsrf():
                hdrs["X-XSRF-TOKEN"] = self.xsrf()
            if method == "POST":
                hdrs["Idempotency-Key"] = str(uuid.uuid4())
        data = None
        if body is not None:
            data = json.dumps(body).encode("utf-8")
            hdrs["Content-Type"] = "application/json"
        if headers:
            hdrs.update(headers)
        r = urllib.request.Request(BASE + path, data=data, headers=hdrs, method=method)
        try:
            with self.opener.open(r) as resp:
                raw = resp.read().decode("utf-8")
                return resp.status, (json.loads(raw) if raw else None), raw
        except urllib.error.HTTPError as e:
            raw = e.read().decode("utf-8")
            return e.code, (json.loads(raw) if raw and raw.startswith("{") else None), raw


org = Client()
st, _, raw = org.req("POST", "/api/v1/auth/login", {"username": "scorerorg", "password": "module5 demo pass 2026"})
check("organizer login", st == 200, raw)

tid = os.environ["DEMO_TID"]
match_id = os.environ["DEMO_MATCH_ID"]
viewer_code = os.environ["DEMO_VIEWER_CODE"]
home_id = os.environ["DEMO_HOME_ID"]
away_id = os.environ["DEMO_AWAY_ID"]
h0, h1 = os.environ["DEMO_H0"], os.environ["DEMO_H1"]
a0, a1 = os.environ["DEMO_A0"], os.environ["DEMO_A1"]

base = f"/api/v1/tournaments/{tid}/matches/{match_id}/scoring"

# 1. Initial scoring view
st, v, raw = org.req("GET", base)
check("initial LINEUPS_SET view", st == 200 and v["status"] == "LINEUPS_SET", raw)

# 2. Toss
st, v, raw = org.req("POST", f"{base}/toss", {"wonByTeamId": home_id, "decision": "BAT"}, {"If-Match": str(v["version"])})
check("toss recorded -> LIVE innings 1", st == 200 and v["status"] == "LIVE" and v["currentInnings"] == "1", raw)

# 3. No-ball (free hit) + 1D
st, v, raw = org.req("POST", f"{base}/balls", {
    "ballNumber": 1, "control": "NO_BALL", "runs": 0,
    "strikerSquadMemberId": h0, "nonStrikerSquadMemberId": h1, "bowlerSquadMemberId": a0,
})
check("no-ball sets freeHitPending", st == 200 and v["freeHitPending"] is True and v["score"]["runs"] == 1, raw)

st, v, raw = org.req("POST", f"{base}/balls", {
    "ballNumber": 2, "control": "ONE", "runs": 1,
    "strikerSquadMemberId": h0, "nonStrikerSquadMemberId": h1, "bowlerSquadMemberId": a0,
})
check("1D accumulates 2/0 (0.1 ov) and clears freeHitPending", st == 200 and v["freeHitPending"] is False and v["score"]["runs"] == 2 and v["score"]["legalBalls"] == 1, raw)

# 4. Suspend & Resume
st, v, raw = org.req("POST", f"{base}/suspend", {"reason": "Light rain"}, {"If-Match": str(v["version"])})
check("suspend -> SUSPENDED", st == 200 and v["status"] == "SUSPENDED", raw)

st, v, raw = org.req("POST", f"{base}/resume", {}, {"If-Match": str(v["version"])})
check("resume -> LIVE", st == 200 and v["status"] == "LIVE", raw)

# 5. Propose & approve correction (1D -> TWO)
st, dels, raw = org.req("GET", f"{base}/deliveries")
ball2_id = dels[1]["id"]
st, corr, raw = org.req("POST", f"{base}/corrections", {
    "deliveryId": ball2_id, "proposedChange": {"control": "TWO", "runs": 2}, "reason": "Was 2D not 1D",
})
check("correction proposed -> PENDING", st == 200 and corr["status"] == "PENDING", raw)

st, dec, raw = org.req("POST", f"{base}/corrections/{corr['id']}/decide", {"approve": True})
check("correction approved", st == 200 and dec["status"] == "APPROVED", raw)

st, v, raw = org.req("GET", base)
check("score recalculated to 3/0", st == 200 and v["score"]["runs"] == 3, raw)

# 6. Transition to innings 2 (target = 4)
st, v, raw = org.req("POST", f"{base}/end-innings", {}, {"If-Match": str(v["version"])})
check("end-innings flips to innings 2 with target 4", st == 200 and v["currentInnings"] == "2" and v["target"] == 4 and v["battingTeamId"] == away_id, raw)

# 7. Chase target 4 in innings 2 (2D + 2D)
st, v, raw = org.req("POST", f"{base}/balls", {
    "ballNumber": 1, "control": "TWO", "runs": 2,
    "strikerSquadMemberId": a0, "nonStrikerSquadMemberId": a1, "bowlerSquadMemberId": h0,
})
st, v, raw = org.req("POST", f"{base}/balls", {
    "ballNumber": 2, "control": "TWO", "runs": 2,
    "strikerSquadMemberId": a0, "nonStrikerSquadMemberId": a1, "bowlerSquadMemberId": h0,
})
check("innings 2 chase reaches 4/0", st == 200 and v["score"]["runs"] == 4, raw)

# 8. Submit & Confirm Official result
st, v, raw = org.req("POST", f"{base}/submit", {}, {"If-Match": str(v["version"])})
check("submit -> AWAITING_CONFIRMATION", st == 200 and v["status"] == "AWAITING_CONFIRMATION", raw)

st, v, raw = org.req("POST", f"{base}/confirm", {}, {"If-Match": str(v["version"])})
check("confirm -> OFFICIAL", st == 200 and v["status"] == "OFFICIAL", raw)

# 9. Standings & Public scorecard privacy
st, table, raw = org.req("GET", f"/api/v1/tournaments/{tid}/standings")
check("standings updated (away winner has 2 pts)", st == 200 and table[0]["teamId"] == away_id and table[0]["points"] == 2, raw)

pub = Client()
st, pv, praw = pub.req("GET", f"/api/v1/viewer/{viewer_code}/matches/{match_id}/scoring")
check("public scorecard Official and allow-listed", st == 200 and pv["status"] == "OFFICIAL" and "version" not in praw and "pendingCorrection" not in praw, praw)

st, pdels, praw = pub.req("GET", f"/api/v1/viewer/{viewer_code}/matches/{match_id}/scoring/deliveries")
check("public deliveries include both innings", st == 200 and {d["innings"] for d in pdels} == {"1", "2"}, praw)

if fails:
    print("FAILED:", fails)
    sys.exit(1)
print("ALL MODULE 5 SMOKE CHECKS PASSED")
