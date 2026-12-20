# Bruno API test collection

Part of the BoliBazz full-source export. Each file below is exact. Recreate with `python docs/rebuild/restore_from_docs.py <folder>` or copy by hand.

| File | Lines |
|---|---|
| `api-tests/01-csrf.bru` | 17 |
| `api-tests/02-sign-in.bru` | 22 |
| `api-tests/03-create-tournament.bru` | 33 |
| `api-tests/04-get-rules.bru` | 23 |
| `api-tests/05-preview-8-teams.bru` | 28 |
| `api-tests/06-save-8-teams.bru` | 37 |
| `api-tests/07-access.bru` | 25 |
| `api-tests/08-viewer-read.bru` | 21 |
| `api-tests/09-create-scorer.bru` | 18 |
| `api-tests/10-set-registration-fee.bru` | 37 |
| `api-tests/10-sign-out.bru` | 17 |
| `api-tests/11-register-player.bru` | 31 |
| `api-tests/12-verify-payment.bru` | 19 |
| `api-tests/13-verify-payment-repeat.bru` | 19 |
| `api-tests/14-approve-player.bru` | 23 |
| `api-tests/15-pool-status.bru` | 20 |
| `api-tests/16-register-second-player.bru` | 29 |
| `api-tests/17-verify-payment-second.bru` | 18 |
| `api-tests/18-release-unapproved.bru` | 23 |
| `api-tests/19-refunds-ledger.bru` | 20 |
| `api-tests/20-viewer-privacy-check.bru` | 21 |
| `api-tests/bruno.json` | 6 |
| `api-tests/collection.bru` | 30 |
| `api-tests/environments/local.bru` | 7 |

<!-- FILE: api-tests/01-csrf.bru -->
### `api-tests/01-csrf.bru`
```text
meta {
  name: Get CSRF cookie
  type: http
  seq: 1
}

get {
  url: {{baseUrl}}/api/v1/auth/me
  body: none
  auth: none
}

tests {
  test("issues the XSRF-TOKEN cookie", function() {
    expect(bru.getVar("xsrf")).to.be.a("string");
  });
}
```

<!-- FILE: api-tests/02-sign-in.bru -->
### `api-tests/02-sign-in.bru`
```text
meta {
  name: Sign in
  type: http
  seq: 2
}

post {
  url: {{baseUrl}}/api/v1/auth/login
  body: json
  auth: none
}

body:json {
  { "username": "{{username}}", "password": "{{password}}" }
}

tests {
  test("signed in with a password already set", function() {
    expect(res.status).to.equal(200);
    expect(res.body.mustChangePassword).to.equal(false);
  });
}
```

<!-- FILE: api-tests/03-create-tournament.bru -->
### `api-tests/03-create-tournament.bru`
```text
meta {
  name: Create tournament
  type: http
  seq: 3
}

post {
  url: {{baseUrl}}/api/v1/tournaments
  body: json
  auth: none
}

body:json {
  { "name": "Bruno Cup {{runId}}", "source": { "type": "DEFAULTS" } }
}

script:pre-request {
  const hex = () => Math.floor(Math.random() * 16).toString(16);
  const uuid = "xxxxxxxx-xxxx-4xxx-8xxx-xxxxxxxxxxxx".replace(/x/g, hex);
  req.setHeader("Idempotency-Key", uuid);
  bru.setVar("runId", String(Date.now()).slice(-6));
}

script:post-response {
  bru.setVar("tid", res.body.id);
}

tests {
  test("201 created in setup", function() {
    expect(res.status).to.equal(201);
    expect(res.body.stage).to.equal("SETUP");
  });
}
```

<!-- FILE: api-tests/04-get-rules.bru -->
### `api-tests/04-get-rules.bru`
```text
meta {
  name: Get rules and impact
  type: http
  seq: 4
}

get {
  url: {{baseUrl}}/api/v1/tournaments/{{tid}}/rules
  body: none
  auth: none
}

script:post-response {
  bru.setVar("rules", JSON.stringify(res.body.rules));
  bru.setVar("rulesVersion", String(res.body.version));
}

tests {
  test("6 x 8 = 48 players, 15 league matches", function() {
    expect(res.body.impact.requiredPool).to.equal(48);
    expect(res.body.impact.leagueMatches).to.equal(15);
  });
}
```

<!-- FILE: api-tests/05-preview-8-teams.bru -->
### `api-tests/05-preview-8-teams.bru`
```text
meta {
  name: Preview 8 teams (AC-SET-01)
  type: http
  seq: 5
}

post {
  url: {{baseUrl}}/api/v1/tournaments/{{tid}}/rules/preview
  body: json
  auth: none
}

body:json {
  {}
}

script:pre-request {
  const r = JSON.parse(bru.getVar("rules"));
  r.teamCount = 8;
  req.setBody(r);
}

tests {
  test("48 -> 64 and 15 -> 28", function() {
    expect(res.body.changes.requiredPool).to.eql([48, 64]);
    expect(res.body.changes.leagueMatches).to.eql([15, 28]);
  });
}
```

<!-- FILE: api-tests/06-save-8-teams.bru -->
### `api-tests/06-save-8-teams.bru`
```text
meta {
  name: Save 8 teams
  type: http
  seq: 6
}

put {
  url: {{baseUrl}}/api/v1/tournaments/{{tid}}/rules
  body: json
  auth: none
}

headers {
  If-Match: {{rulesVersion}}
}

body:json {
  {}
}

script:pre-request {
  const r = JSON.parse(bru.getVar("rules"));
  r.teamCount = 8;
  req.setBody(r);
}

script:post-response {
  bru.setVar("rules", JSON.stringify(res.body.rules));
  bru.setVar("rulesVersion", String(res.body.version));
}

tests {
  test("saved with pool 64", function() {
    expect(res.status).to.equal(200);
    expect(res.body.impact.requiredPool).to.equal(64);
  });
}
```

<!-- FILE: api-tests/07-access.bru -->
### `api-tests/07-access.bru`
```text
meta {
  name: Access (viewer code)
  type: http
  seq: 7
}

get {
  url: {{baseUrl}}/api/v1/tournaments/{{tid}}/access
  body: none
  auth: none
}

script:post-response {
  bru.setVar("viewerCode", res.body.viewerCode);
  bru.setVar("registrationToken", res.body.registrationUrl.split("/").pop());
}

tests {
  test("has an 8-character viewer code", function() {
    expect(res.body.viewerCode).to.match(/^[A-Z2-9]{8}$/);
  });
  test("has a registration link", function() {
    expect(res.body.registrationUrl).to.contain("/r/");
  });
}
```

<!-- FILE: api-tests/08-viewer-read.bru -->
### `api-tests/08-viewer-read.bru`
```text
meta {
  name: Viewer reads by code
  type: http
  seq: 8
}

get {
  url: {{baseUrl}}/api/v1/viewer/{{viewerCode}}
  body: none
  auth: none
}

tests {
  test("public summary, no private fields", function() {
    expect(res.status).to.equal(200);
    expect(res.body.impact.requiredPool).to.equal(64);
    const text = JSON.stringify(res.body);
    expect(text).to.not.contain("registration");
    expect(text).to.not.contain("Inr");
  });
}
```

<!-- FILE: api-tests/09-create-scorer.bru -->
### `api-tests/09-create-scorer.bru`
```text
meta {
  name: Create scorer login
  type: http
  seq: 9
}

post {
  url: {{baseUrl}}/api/v1/tournaments/{{tid}}/access/scorer
  body: none
  auth: none
}

tests {
  test("temporary password shown once", function() {
    expect(res.status).to.equal(201);
    expect(res.body.temporaryPassword).to.have.length(12);
  });
}
```

<!-- FILE: api-tests/10-set-registration-fee.bru -->
### `api-tests/10-set-registration-fee.bru`
```text
meta {
  name: Set registration fee to 500
  type: http
  seq: 10
}

put {
  url: {{baseUrl}}/api/v1/tournaments/{{tid}}/rules
  body: json
  auth: none
}

headers {
  If-Match: {{rulesVersion}}
}

body:json {
  {}
}

script:pre-request {
  const r = JSON.parse(bru.getVar("rules"));
  r.registrationFeeInr = 500;
  req.setBody(r);
}

script:post-response {
  bru.setVar("rules", JSON.stringify(res.body.rules));
  bru.setVar("rulesVersion", String(res.body.version));
}

tests {
  test("fee saved", function() {
    expect(res.status).to.equal(200);
    expect(res.body.rules.registrationFeeInr).to.equal(500);
  });
}
```

<!-- FILE: api-tests/10-sign-out.bru -->
### `api-tests/10-sign-out.bru`
```text
meta {
  name: Sign out
  type: http
  seq: 21
}

post {
  url: {{baseUrl}}/api/v1/auth/logout
  body: none
  auth: none
}

tests {
  test("204", function() {
    expect(res.status).to.equal(204);
  });
}
```

<!-- FILE: api-tests/11-register-player.bru -->
### `api-tests/11-register-player.bru`
```text
meta {
  name: Player self-registers (AC-REG-01)
  type: http
  seq: 11
}

post {
  url: {{baseUrl}}/api/v1/register/{{registrationToken}}
  body: multipartForm
  auth: none
}

body:multipart-form {
  name: Rohit Bruno
  phone: 9000000001
  declaredBatting: true
  declaredBowling: false
  submittedBy: SELF
}

script:post-response {
  bru.setVar("applicantId", res.body.applicantId);
  bru.setVar("applicantPhone", "9000000001");
}

tests {
  test("201 submitted, fee quoted", function() {
    expect(res.status).to.equal(201);
    expect(res.body.message).to.contain("500");
  });
}
```

<!-- FILE: api-tests/12-verify-payment.bru -->
### `api-tests/12-verify-payment.bru`
```text
meta {
  name: Verify cash payment (C-67)
  type: http
  seq: 12
}

post {
  url: {{baseUrl}}/api/v1/tournaments/{{tid}}/applicants/{{applicantId}}/verify-payment
  body: none
  auth: none
}

tests {
  test("payment verified, not a repeat", function() {
    expect(res.status).to.equal(200);
    expect(res.body.alreadyRecorded).to.equal(false);
    expect(res.body.applicant.status).to.equal("PAYMENT_VERIFIED");
  });
}
```

<!-- FILE: api-tests/13-verify-payment-repeat.bru -->
### `api-tests/13-verify-payment-repeat.bru`
```text
meta {
  name: Verify payment again is idempotent (AC-REG-03, E-02)
  type: http
  seq: 13
}

post {
  url: {{baseUrl}}/api/v1/tournaments/{{tid}}/applicants/{{applicantId}}/verify-payment
  body: none
  auth: none
}

tests {
  test("second confirm is a no-op, same applicant", function() {
    expect(res.status).to.equal(200);
    expect(res.body.alreadyRecorded).to.equal(true);
    expect(res.body.applicant.status).to.equal("PAYMENT_VERIFIED");
  });
}
```

<!-- FILE: api-tests/14-approve-player.bru -->
### `api-tests/14-approve-player.bru`
```text
meta {
  name: Approve as Batsman (AC-APP-03)
  type: http
  seq: 14
}

post {
  url: {{baseUrl}}/api/v1/tournaments/{{tid}}/applicants/{{applicantId}}/approve
  body: json
  auth: none
}

body:json {
  { "role": "BATSMAN", "priceGroupId": null }
}

tests {
  test("approved in the declared role", function() {
    expect(res.status).to.equal(200);
    expect(res.body.status).to.equal("APPROVED");
    expect(res.body.approvedRole).to.equal("BATSMAN");
  });
}
```

<!-- FILE: api-tests/15-pool-status.bru -->
### `api-tests/15-pool-status.bru`
```text
meta {
  name: Pool status reflects the approval
  type: http
  seq: 15
}

get {
  url: {{baseUrl}}/api/v1/tournaments/{{tid}}/applicants/pool
  body: none
  auth: none
}

tests {
  test("at least one batsman approved, pool still open", function() {
    expect(res.status).to.equal(200);
    expect(res.body.requiredPool).to.equal(64);
    expect(res.body.approvedCount).to.be.at.least(1);
    expect(res.body.byRole.BATSMAN.approved).to.be.at.least(1);
  });
}
```

<!-- FILE: api-tests/16-register-second-player.bru -->
### `api-tests/16-register-second-player.bru`
```text
meta {
  name: Helper registers a second player (AC-REG-01 helper path)
  type: http
  seq: 16
}

post {
  url: {{baseUrl}}/api/v1/register/{{registrationToken}}
  body: multipartForm
  auth: none
}

body:multipart-form {
  name: Priya Bowler
  phone: 9000000002
  declaredBatting: false
  declaredBowling: true
  submittedBy: HELPER
}

script:post-response {
  bru.setVar("applicantId2", res.body.applicantId);
}

tests {
  test("201 submitted", function() {
    expect(res.status).to.equal(201);
  });
}
```

<!-- FILE: api-tests/17-verify-payment-second.bru -->
### `api-tests/17-verify-payment-second.bru`
```text
meta {
  name: Verify the second player's payment
  type: http
  seq: 17
}

post {
  url: {{baseUrl}}/api/v1/tournaments/{{tid}}/applicants/{{applicantId2}}/verify-payment
  body: none
  auth: none
}

tests {
  test("payment verified", function() {
    expect(res.status).to.equal(200);
    expect(res.body.applicant.status).to.equal("PAYMENT_VERIFIED");
  });
}
```

<!-- FILE: api-tests/18-release-unapproved.bru -->
### `api-tests/18-release-unapproved.bru`
```text
meta {
  name: Release a paid-but-unapproved player (AC-FEE-02)
  type: http
  seq: 18
}

post {
  url: {{baseUrl}}/api/v1/tournaments/{{tid}}/applicants/{{applicantId2}}/release
  body: json
  auth: none
}

body:json {
  {}
}

tests {
  test("released and a full refund recorded", function() {
    expect(res.status).to.equal(200);
    expect(res.body.alreadyRecorded).to.equal(false);
    expect(res.body.applicant.status).to.equal("RELEASED");
  });
}
```

<!-- FILE: api-tests/19-refunds-ledger.bru -->
### `api-tests/19-refunds-ledger.bru`
```text
meta {
  name: Refunds ledger shows the release
  type: http
  seq: 19
}

get {
  url: {{baseUrl}}/api/v1/tournaments/{{tid}}/applicants/refunds
  body: none
  auth: none
}

tests {
  test("one refund of the registration fee", function() {
    expect(res.status).to.equal(200);
    expect(res.body).to.have.length(1);
    expect(res.body[0].applicantName).to.equal("Priya Bowler");
    expect(res.body[0].recordedAmount).to.equal(500);
  });
}
```

<!-- FILE: api-tests/20-viewer-privacy-check.bru -->
### `api-tests/20-viewer-privacy-check.bru`
```text
meta {
  name: Viewer summary never exposes applicant phone numbers (BR-ACC-02 pattern)
  type: http
  seq: 20
}

get {
  url: {{baseUrl}}/api/v1/viewer/{{viewerCode}}
  body: none
  auth: none
}

tests {
  test("no applicant phone numbers in the public summary", function() {
    expect(res.status).to.equal(200);
    const text = JSON.stringify(res.body);
    expect(text).to.not.contain("9000000001");
    expect(text).to.not.contain("9000000002");
    expect(text).to.not.contain("applicant");
  });
}
```

<!-- FILE: api-tests/bruno.json -->
### `api-tests/bruno.json`
```json
{
  "version": "1",
  "name": "BoliBazz API",
  "type": "collection",
  "ignore": ["node_modules", ".git"]
}
```

<!-- FILE: api-tests/collection.bru -->
### `api-tests/collection.bru`
```text
script:pre-request {
  // Send the session and CSRF cookies we were given, plus the X-XSRF-TOKEN header the API requires on writes.
  const xsrf = bru.getVar("xsrf");
  const session = bru.getVar("session");
  const cookies = [];
  if (session) cookies.push("SESSION=" + session);
  if (xsrf) {
    cookies.push("XSRF-TOKEN=" + xsrf);
    req.setHeader("X-XSRF-TOKEN", xsrf);
  }
  if (cookies.length) req.setHeader("Cookie", cookies.join("; "));
}

script:post-response {
  const sc = res.getHeader("set-cookie");
  const list = Array.isArray(sc) ? sc : (sc ? [sc] : []);
  for (const c of list) {
    const m = c.match(/^(SESSION|XSRF-TOKEN)=([^;]*)/);
    if (m) bru.setVar(m[1] === "SESSION" ? "session" : "xsrf", m[2]);
  }
}

docs {
  Organizer journey for modules 1-2 (C-54): sign in, create a tournament, preview and save 8 teams,
  read it as a viewer, create the scorer login, set the registration fee, register two players
  (self and helper), verify and re-verify payment (idempotent), approve one, release the other with
  a refund, check the pool and refunds ledger, confirm the viewer summary stays private, sign out.
  Run: npx @usebruno/cli run --env local --env-var password=<your password>
  Every other endpoint is in Swagger UI at /swagger-ui.
}
```

<!-- FILE: api-tests/environments/local.bru -->
### `api-tests/environments/local.bru`
```text
vars {
  baseUrl: http://localhost:8080
  username: admin
}
vars:secret [
  password
]
```
