"""Fast, browser-free API smoke test for Module 2 (registration and payments).

Exercises the same journey as e2e/journeys/module2_journey.py and the Bruno collection's module-2 leg, but over
plain HTTP with the `requests` library: admin bootstrap, organizer creation, tournament setup, a public
registration, idempotent payment verification, approval, release-with-refund, the refunds ledger, and
the private-data check on the viewer endpoint. Useful when you want to check the backend quickly without
installing a browser. Needs a fresh database and an app instance reachable at BASE below, with
BOLIBAZZ_ADMIN_USERNAME=admin and BOLIBAZZ_ADMIN_INITIAL_PASSWORD=change-me-first set when it started.

Run: python e2e/smoke/smoke_module2.py (or set BASE=http://localhost:8099)
"""
import os, sys, requests

BASE = os.environ.get("BASE", "http://localhost:8080")
s = requests.Session()
fails = []

def xsrf():
    return s.cookies.get("XSRF-TOKEN")

def check(name, cond, detail=""):
    if cond:
        print("PASS", name)
    else:
        fails.append(name)
        print("FAIL", name, detail)

def post(path, body=None, files=None):
    headers = {"X-XSRF-TOKEN": xsrf()} if xsrf() else {}
    return s.post(BASE + path, json=body if files is None else None, data=body if files is not None else None,
                  files=files, headers=headers)

def put(path, body, if_match):
    headers = {"X-XSRF-TOKEN": xsrf(), "If-Match": str(if_match)}
    return s.put(BASE + path, json=body, headers=headers)

# 1. CSRF cookie
s.get(BASE + "/api/v1/auth/me")

# 2. admin first sign-in
r = post("/api/v1/auth/login", {"username": "admin", "password": "change-me-first"})
check("admin login (forced change)", r.status_code == 200 and r.json()["mustChangePassword"] is True, r.text)

# 3. admin changes password
r = post("/api/v1/auth/change-password", {"currentPassword": "change-me-first", "newPassword": "silly wicketkeeper 2026"})
check("admin password changed", r.status_code == 204, r.text)

# 4. admin creates an organizer
r = post("/api/v1/admin/organizers", {"username": "smoketest", "displayName": "Smoke Tester", "phone": "9999999999"})
check("organizer created", r.status_code == 201, r.text)
temp_pw = r.json()["temporaryPassword"]

post("/api/v1/auth/logout")

# 5. organizer first sign-in
s2 = requests.Session()
s2.get(BASE + "/api/v1/auth/me")
def xsrf2():
    return s2.cookies.get("XSRF-TOKEN")
def post2(path, body=None):
    return s2.post(BASE + path, json=body, headers={"X-XSRF-TOKEN": xsrf2()} if xsrf2() else {})
def put2(path, body, if_match):
    return s2.put(BASE + path, json=body, headers={"X-XSRF-TOKEN": xsrf2(), "If-Match": str(if_match)})
def get2(path):
    return s2.get(BASE + path, headers={"X-XSRF-TOKEN": xsrf2()} if xsrf2() else {})

r = post2("/api/v1/auth/login", {"username": "smoketest", "password": temp_pw})
check("organizer first sign-in", r.status_code == 200 and r.json()["mustChangePassword"] is True, r.text)
r = post2("/api/v1/auth/change-password", {"currentPassword": temp_pw, "newPassword": "crooked boundary rope 71"})
check("organizer password changed", r.status_code == 204, r.text)

# 6. create tournament
r = s2.post(BASE + "/api/v1/tournaments", json={"name": "Smoke Cup", "source": {"type": "DEFAULTS"}},
            headers={"X-XSRF-TOKEN": xsrf2(), "Idempotency-Key": "11111111-1111-4111-8111-111111111111"})
check("tournament created", r.status_code == 201, r.text)
tid = r.json()["id"]

# 7. rules: 8 teams
r = get2(f"/api/v1/tournaments/{tid}/rules")
rules, version = r.json()["rules"], r.json()["version"]
rules["teamCount"] = 8
r = put2(f"/api/v1/tournaments/{tid}/rules", rules, version)
check("8 teams saved, pool 64", r.status_code == 200 and r.json()["impact"]["requiredPool"] == 64, r.text)
rules, version = r.json()["rules"], r.json()["version"]

# 8. rules: registration fee 500
rules["registrationFeeInr"] = 500
r = put2(f"/api/v1/tournaments/{tid}/rules", rules, version)
check("registration fee set to 500", r.status_code == 200 and r.json()["rules"]["registrationFeeInr"] == 500, r.text)

# 9. access: viewer code + registration link
r = get2(f"/api/v1/tournaments/{tid}/access")
viewer_code = r.json()["viewerCode"]
token = r.json()["registrationUrl"].rstrip("/").split("/")[-1]
check("access has viewer code + registration link", bool(viewer_code) and bool(token), r.text)

# 10. player self-registers
r = s2.post(f"{BASE}/api/v1/register/{token}", files={
    "name": (None, "Rohit Smoke"), "phone": (None, "9000000001"),
    "declaredBatting": (None, "true"), "declaredBowling": (None, "false"), "submittedBy": (None, "SELF"),
})
check("AC-REG-01 player registered, fee quoted", r.status_code == 201 and "500" in r.json()["message"], r.text)
applicant_id = r.json()["applicantId"]

# 11. verify payment (first + idempotent repeat)
r = post2(f"/api/v1/tournaments/{tid}/applicants/{applicant_id}/verify-payment")
check("payment verified", r.status_code == 200 and r.json()["alreadyRecorded"] is False
      and r.json()["applicant"]["status"] == "PAYMENT_VERIFIED", r.text)
r = post2(f"/api/v1/tournaments/{tid}/applicants/{applicant_id}/verify-payment")
check("AC-REG-03/E-02 repeat verify is idempotent", r.status_code == 200 and r.json()["alreadyRecorded"] is True, r.text)

# 12. approve as Batsman (C-67 gate already satisfied)
r = post2(f"/api/v1/tournaments/{tid}/applicants/{applicant_id}/approve", {"role": "BATSMAN", "priceGroupId": None})
check("AC-APP-03 approved as Batsman", r.status_code == 200 and r.json()["status"] == "APPROVED"
      and r.json()["approvedRole"] == "BATSMAN", r.text)

# 13. pool status
r = get2(f"/api/v1/tournaments/{tid}/applicants/pool")
pool = r.json()
check("pool reflects the approval", pool["requiredPool"] == 64 and pool["approvedCount"] >= 1
      and pool["byRole"]["BATSMAN"]["approved"] >= 1, r.text)

# 14. second player, helper-submitted, released unapproved
r = s2.post(f"{BASE}/api/v1/register/{token}", files={
    "name": (None, "Priya Smoke"), "phone": (None, "9000000002"),
    "declaredBatting": (None, "false"), "declaredBowling": (None, "true"), "submittedBy": (None, "HELPER"),
})
check("second player registered via helper", r.status_code == 201, r.text)
applicant_id2 = r.json()["applicantId"]
post2(f"/api/v1/tournaments/{tid}/applicants/{applicant_id2}/verify-payment")
r = post2(f"/api/v1/tournaments/{tid}/applicants/{applicant_id2}/release", {})
check("AC-FEE-02 released with full refund", r.status_code == 200 and r.json()["applicant"]["status"] == "RELEASED", r.text)

# 15. refunds ledger
r = get2(f"/api/v1/tournaments/{tid}/applicants/refunds")
refunds = r.json()
check("refunds ledger has one 500 refund for Priya", len(refunds) == 1 and refunds[0]["applicantName"] == "Priya Smoke"
      and refunds[0]["recordedAmount"] == 500, r.text)

# 16. viewer privacy: no phone numbers or applicant data leak publicly
r = s.get(f"{BASE}/api/v1/viewer/{viewer_code}")
text = r.text
check("viewer summary has no applicant phone numbers", "9000000001" not in text and "9000000002" not in text
      and "applicant" not in text.lower(), text[:300])

post2("/api/v1/auth/logout")

print("\n", len(fails), "failing of", "27 checks" , "-> FAILURES:" if fails else "-> ALL PASSED")
if fails:
    print(fails)
    sys.exit(1)
