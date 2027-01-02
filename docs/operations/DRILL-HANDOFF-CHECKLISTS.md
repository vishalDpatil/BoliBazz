# BoliBuzz Operational Drill Handoff Checklists

Date: 2026-12-30  
Branch: `feature/bolibuzz-2.0`  
Status: **Ready for execution outside sandbox — NOT YET EXECUTED**  
Related: [TEST_REPORT.md](../TEST_REPORT.md) · [FINAL_REVIEW.md](../FINAL_REVIEW.md) · [PROD-GO-LIVE.md](PROD-GO-LIVE.md) · [14-module-7-staging-rehearsal.md](../architecture/14-module-7-staging-rehearsal.md)

> [!IMPORTANT]
> **Data Isolation Rule:** Never run drills, backups/restores, load tests, or synthetic data generators against a live tournament database. Always use a **dedicated copy** of production-like data in an **isolated Docker Compose project name** (`-p bolibazz-drill`) with separate ports and volumes.
>
> **Approval Rule (`AGENTS.md` #9):** Do not deploy to any public staging or production server without explicit owner approval.

---

## Pre-Flight Access & Prerequisites

Before starting any drill, the operator needs:

- [ ] **Docker Engine access** (Windows Docker Desktop running, terminal outside sandbox with permission to `npipe:////./pipe/docker_engine`).
- [ ] **Optional isolated staging host** (only if testing TLS/Caddy/real-phone over HTTPS; requires owner approval #1 per `AGENTS.md` #9).
- [ ] **Dedicated Compose project** so existing volumes (`bolibazz_pgdata` on port `5432`/`8080`) remain untouched:
  - Example env: `BOLIBAZZ_PORT=18082`, `BOLIBAZZ_DB_PORT=15432`, `COMPOSE_PROJECT_NAME=bolibazz-drill`.
- [ ] **One or two real phones** (at least 1 Android Chrome + ideally 1 iOS Safari) on the same LAN or HTTPS staging URL for QR camera handoff and mobile usability.
- [ ] **Human participants** (minimum 4 roles): 1 Organizer, 1 Scorer, 1 Team Owner, 1 Viewer. (For usability trials, include at least one non-developer per role.)
- [ ] **Evidence folder**: `tmp/drills/<yyyy-mm-dd>/` (keep any DB dumps, JSON outputs with tokens, and real-like data **private**; never commit dumps or tokens to git).

---

## Drill 1 — Production-Like DB Backup, `V022`–`V025` Upgrade & Restore Drill

**Goal:** Prove that a production-like PostgreSQL copy upgrades cleanly through Flyway `V022`–`V025`, backs up with `scripts/backup-db.ps1` (or `.sh`), survives simulated data loss, and restores cleanly with `scripts/restore-db.ps1` (or `.sh`) without touching the original DB.

### Exact Setup
1. Open PowerShell **outside** the sandbox in `C:\Users\Vishal\git\BoliBuzz`.
2. Create a private evidence directory:
   ```powershell
   New-Item -ItemType Directory -Force tmp/drills/db-restore | Out-Null
   ```
3. Set isolated project variables (do **not** reuse default `bolibazz` / port `8080` / `5432`):
   ```powershell
   $env:COMPOSE_PROJECT_NAME = "bolibazz-drill"
   $env:BOLIBAZZ_PORT = "18082"
   $env:BOLIBAZZ_DB_PORT = "15432"
   $env:BOLIBAZZ_DB_USER = "bolibazz"
   $env:BOLIBAZZ_DB_PASSWORD = "drill-local-only-change-me"
   $env:BOLIBAZZ_PUBLIC_BASE_URL = "http://localhost:18082"
   $env:BOLIBAZZ_SECURE_COOKIES = "false"
   $env:BOLIBAZZ_SWAGGER_ENABLED = "false"
   $env:BOLIBAZZ_ADMIN_USERNAME = "admin"
   $env:BOLIBAZZ_ADMIN_INITIAL_PASSWORD = "DrillAdminInitial#2026"
   $env:BOLIBAZZ_REGISTRATION_MAX_SUBMISSIONS_PER_MINUTE = "120"
   ```
4. Start the isolated stack:
   ```powershell
   docker compose up -d --build
   docker compose ps
   ```

### Safe Test Data
- **Preferred:** A sanitized **copy** of a production-like dump (no real phone numbers, payment references, or credentials). Store it in `tmp/drills/db-restore/source-copy.sql.gz`.
- **Fallback (synthetic):** Run `e2e/journeys/module7_rehearsal.py` against `http://localhost:18082` to generate a realistic 48-player tournament (6 teams × 8 players, 6 captains, 36/42 Round 1 sales, 6 Round 2 automatic sales, 15 league matches + Final).

### Steps
1. **Confirm baseline:** Verify `db` and `app` are both `healthy` in `docker compose ps`.
2. **If testing upgrade from an existing copy:**
   - Stop `app`: `docker compose stop app`
   - Restore the source copy into the **drill** DB only: `.\scripts\restore-db.ps1 .\tmp\drills\db-restore\source-copy.sql.gz`
   - Start `app`: `docker compose up -d --no-deps app`
   - Inspect Flyway logs: `docker compose logs --tail=120 app`
3. **Check Flyway history:**
   ```powershell
   docker compose exec -T db psql -U bolibazz -d bolibazz -c "SELECT version, description, success FROM flyway_schema_history ORDER BY installed_rank;"
   ```
4. **Capture pre-backup row counts & tournament ID / viewer code:**
   ```powershell
   docker compose exec -T db psql -U bolibazz -d bolibazz -c "SELECT count(*) AS tournaments FROM tournament; SELECT count(*) AS applicants FROM applicant; SELECT count(*) AS squad_members FROM squad_member; SELECT count(*) AS matches FROM match; SELECT count(*) AS deliveries FROM delivery;"
   ```
5. **Take fresh backup:**
   ```powershell
   .\scripts\backup-db.ps1 -BackupDir .\tmp\drills\db-restore
   Get-Item .\tmp\drills\db-restore\bolibazz-*.sql.gz | Select-Object Name, Length, LastWriteTime
   ```
6. **Simulate data loss (inside `bolibazz-drill` ONLY):**
   - Double-check `$env:COMPOSE_PROJECT_NAME -eq "bolibazz-drill"` before running.
   - Stop `app`: `docker compose stop app`
   - Truncate:
     ```powershell
     docker compose exec -T db psql -U bolibazz -d bolibazz -c "TRUNCATE tournament CASCADE;"
     docker compose exec -T db psql -U bolibazz -d bolibazz -c "SELECT count(*) AS tournaments_after_truncate FROM tournament;"
     ```
7. **Restore from the fresh backup:**
   ```powershell
   $dump = Get-ChildItem .\tmp\drills\db-restore\bolibazz-*.sql.gz | Sort-Object LastWriteTime -Descending | Select-Object -First 1
   .\scripts\restore-db.ps1 $dump.FullName
   ```
8. **Restart app and verify integrity:**
   ```powershell
   docker compose up -d --no-deps app
   docker compose ps
   ```
   - Re-run the row count query from step 4.
   - If using a rehearsal tournament, run:
     ```powershell
     python e2e/journeys/module7_rehearsal.py --mode verify --tid <TID> --viewer-code <VIEWER_CODE>
     ```
   - Verify HTTP responses:
     - `http://localhost:18082/` → `200 OK`
     - `http://localhost:18082/swagger-ui/index.html` → `404`
     - `http://localhost:18082/api/v1/auth/me` → `401`
     - `http://localhost:18082/api/v1/viewer/<VIEWER_CODE>/standings` → `200 OK` with expected teams and **no** private fields (`phone`, `registrationFee`, `refund`, `pendingApplicants`).

### Expected Results
- Flyway shows `V001` through `V025` all `success = t`.
- Fresh `.sql.gz` dump is created and non-empty.
- After `TRUNCATE tournament CASCADE`, count drops to `0`.
- `restore-db.ps1` completes with exit code `0` and zero SQL errors.
- Post-restore row counts and `module7_rehearsal.py --mode verify` output match pre-backup state (`POST-RESTORE VERIFY OK`).
- Existing default stack on port `8080` / `5432` is untouched.

### Evidence to Capture
- [ ] `docker compose ps` output (before, after restore).
- [ ] Flyway history table output (`V001`–`V025`).
- [ ] Dump filename, byte size, and backup/restore durations (RTO timing).
- [ ] Pre-backup vs post-restore row counts.
- [ ] `module7_rehearsal.py --mode verify` log (redact/keep private if non-synthetic).
- [ ] Confirmation that off-site copy step was tested (if running on staging host).

### Cleanup
```powershell
# Remove the isolated drill stack AND its volumes (do NOT run without confirming project name!)
if ($env:COMPOSE_PROJECT_NAME -eq "bolibazz-drill") {
    docker compose down -v
}
# Delete temporary dumps after archiving anonymized summary metrics
Remove-Item -Recurse -Force tmp/drills/db-restore/*.sql.gz
```

---

## Drill 2 — Sustained 200-Viewer Load Test (Read + SSE Stream)

**Goal:** Measure response latency, error rate, SSE delivery delay, CPU, and RAM under a sustained workload of 200 concurrent viewers hitting the public viewer portal and `/api/v1/viewer/{code}/stream` while live match scoring updates occur.

### Exact Setup
1. Keep the isolated `bolibazz-drill` stack running on `http://localhost:18082` (or an owner-approved staging URL with Caddy `flush_interval -1`).
2. Ensure one synthetic tournament has:
   - Public viewer code `<VIEWER_CODE>`
   - At least one `LIVE` match (to verify live SSE pushes during load)
   - Completed/official standings data (`standings`, `standings/detail`, `outlook`, `leaderboards`).
3. Create evidence folder: `tmp/drills/load-200/`.
4. Have a load generator available (e.g., `k6`, Python `asyncio`/`httpx`, or Locust) running from a **separate** process (or separate machine if targeting staging).

### Safe Test Data
- Synthetic tournament only (no real player data).
- Viewer endpoints only (read-only) for the 200 virtual viewers:
  - `GET /api/v1/viewer/{code}/stream` (long-lived SSE connection)
  - `GET /api/v1/viewer/{code}/standings`
  - `GET /api/v1/viewer/{code}/standings/detail`
  - `GET /api/v1/viewer/{code}/outlook`
  - `GET /api/v1/viewer/{code}/leaderboards`
  - `GET /api/v1/viewer/{code}/captain-draw`
- 1 separate scorer session posting 1 ball every 10–15 seconds during the steady-state window to trigger real `TOURNAMENT_EVENT` broadcasts.

### Steps
1. Record baseline container stats in a separate terminal:
   ```powershell
   docker stats bolibazz-drill-app-1 bolibazz-drill-db-1 --no-stream
   ```
2. Ramp up 200 concurrent viewers over 60 seconds:
   - Hold 200 open SSE streams to `/api/v1/viewer/{code}/stream`.
   - Each virtual viewer polls 1–2 REST endpoints on initial connect and again when a `TOURNAMENT_EVENT` arrives (simulating real browser behavior; avoid unrealistic tight infinite loops unless running a separate stress profile).
3. Sustain for **10 minutes** (minimum). During minutes 2–8, record at least 12–20 live deliveries as the scorer and confirm viewers receive updates without page reload.
4. Capture `docker stats` every 30 seconds during the run.
5. Ramp down cleanly and wait 30 seconds for SSE emitters to close.
6. Check app logs for errors, pool exhaustion, OOM, or unexpected SSE teardown exceptions:
   ```powershell
   docker compose logs --since 15m app > tmp/drills/load-200/app.log
   ```

### Expected Results
- **0% 5xx error rate** and **0% unexpected disconnects** during the 10-minute steady state (note any rate-limit `429` responses if sharing one IP).
- **SSE delivery:** Live ball updates reach connected viewers within ~2 seconds end-to-end; 25s heartbeats keep connections open through reverse proxy (if tested via Caddy).
- **Latency targets (record actuals):** Capture p50, p95, p99 for each read endpoint and time-to-first-SSE-event.
- **Resource stability:** App heap/RSS and DB connections plateau (no unbounded growth or OOM); CPU and memory stay well below container/VM limits.
- **Clean recovery:** After ramp-down, app responds immediately (`200 OK` on `/` and standings) with zero stuck threads/connections.

### Evidence to Capture
- [ ] Load script used and exact parameters (VUs, ramp-up, hold duration, endpoint mix).
- [ ] p50 / p95 / p99 latencies and error counts per endpoint.
- [ ] SSE active connection count, heartbeat receipt confirmation, and ball-to-viewer push latency.
- [ ] `docker stats` CPU/RAM time series (start, peak, end).
- [ ] Excerpt of `app.log` (any warnings/errors, especially SSE teardown or HikariCP timeouts).
- [ ] Go/no-go note comparing results against the target host sizing (e.g., Oracle 6 GB VM).

### Cleanup
- Stop the load generator and confirm active SSE connections drop back to `0`.
- Keep the tournament only if needed for Drills 3–4; otherwise tear down `bolibazz-drill` after all drills finish.

---

## Drill 3 — Physical Camera QR Handoff Drill

**Goal:** Verify on **real mobile phones** that both QR code flows work end-to-end using the native phone camera app (no manual URL typing):
1. **Viewer Share QR** (`ViewerShare.tsx`) opens the public viewer portal.
2. **Owner Draw Invitation QR** (`OwnerDrawPage.tsx`) opens the single-use owner draw slip page, works once, preserves tournament isolation, and invalidates after use.

### Exact Setup
1. **Reachable URL for the phone:**
   - Local LAN: Bind/reach the isolated drill app using the laptop's LAN IP (e.g. `http://192.168.x.x:18082`) with `BOLIBAZZ_PUBLIC_BASE_URL=http://192.168.x.x:18082` (note: browser clipboard/share APIs behave best on HTTPS; document any HTTP-only limitation).
   - **Recommended for full fidelity:** Owner-approved HTTPS staging URL (`BOLIBAZZ_PUBLIC_BASE_URL=https://<staging-host>`, `BOLIBAZZ_SECURE_COOKIES=true`).
2. Phone A: Android (Chrome) with native Camera app.
3. Phone B (if available): iOS (Safari) with native Camera app.
4. Laptop/desktop displaying:
   - Organizer console (`/tournaments/{tid}/auction` → Chitthi draw)
   - Big screen reveal (`/v/{code}/big-screen`)
   - Viewer Share dialog (`Share` button on `/v/{code}`).

### Safe Test Data
- Synthetic tournament in **pre-auction** state with:
  - 6 approved captains (distinct owners)
  - No completed draw assignments yet (so both TEAM and CAPTAIN stages can be delegated via QR).

### Steps
#### Part A — Viewer Share QR
1. On laptop, open `/v/{code}` and click **Share** (`ViewerShare.tsx`).
2. Scan the displayed QR code with Phone A's **native camera** (and Phone B if available).
3. Tap the camera prompt to open the link.
4. Verify the viewer portal loads cleanly with no login prompt, no horizontal overflow, and live updates.
5. Tap **Copy link** and **WhatsApp** buttons on the dialog to verify sharing UX.

#### Part B — Single-Use Owner Draw Invitation QR
1. On laptop (Organizer), open **Auction → Chitthi draw**, choose **Digital** mode, enter distinct owners, and select approved captains.
2. Generate an **owner QR invitation** for Owner 1 (TEAM stage).
3. Scan the QR code with Phone A's native camera.
4. Confirm Phone A opens `/owner-draw/{tid}#<token>` showing `Invitation for <Owner 1>` and button `Draw team slip`.
5. Tap `Draw team slip` on Phone A.
6. Confirm Phone A shows: `Slip drawn. Look at the organizer’s screen for the result.` and strips the `#token` fragment from the address bar.
7. Confirm the **Organizer screen** and **Big Screen (`/v/{code}/big-screen`)** reveal the drawn slip accurately.
8. **Negative check (replay):** On Phone A (or Phone B), re-scan the **same** QR code or refresh the URL. Confirm it shows `This invitation is unavailable. Ask the organizer for a new link.` (single-use enforcement).
9. Repeat one invitation for the **CAPTAIN stage** to confirm both stages work via physical QR scan.
10. **Privacy check:** Confirm `/v/{code}/big-screen` shows only revealed picks and remaining pool counts — never unrevealed picks or private owner tokens.

### Expected Results
- Native camera scans both QR codes quickly from ~30–60 cm distance without cropping or contrast issues.
- Viewer QR opens `/v/{code}` directly on mobile with zero auth prompt.
- Owner QR executes exactly one draw step (`TEAM` or `CAPTAIN`), clears the hash token, updates the organizer/big-screen view, and rejects replay.
- Zero private fields or unrevealed slips leak to public views.

### Evidence to Capture
- [ ] Phone model, OS version, browser version, and test URL scheme (`http://LAN` vs `https://staging`).
- [ ] Photos/screenshots of: Viewer Share dialog, phone opening `/v/{code}`, owner QR screen, `Slip drawn` confirmation, replay-rejected screen, and big-screen reveal.
- [ ] Pass/fail result per device and any camera focus/contrast/HTTP-clipboard issues noted.

### Cleanup
- Discard any unfinished synthetic draw or mark the test tournament clearly as `DRILL-SYNTHETIC`.
- Close the LAN firewall rule / stop exposing port `18082` on LAN once done.

---

## Drill 4 — Human Usability Trials

**Goal:** Observe real participants (not the author) completing core BoliBuzz workflows unassisted on realistic devices, capturing friction points, confusion, misclicks, and timing.

### Exact Setup
1. Isolated `bolibazz-drill` (or owner-approved staging) environment with a fresh synthetic 6-team tournament.
2. Devices:
   - Organizer: laptop/desktop (1280×800+)
   - Scorer: real phone (360–430 px wide)
   - Team Owner: real phone
   - Viewer: real phone (ideally older/smaller screen as well)
3. Facilitator script: give each participant **goal-based tasks** without telling them which button to click. Think aloud encouraged. Do **not** assist unless completely blocked for >2 minutes (record as task fail/assist).

### Safe Test Data
- Synthetic tournament name: `Usability Cup (Synthetic)`.
- Pre-prepared synthetic player list (no real phones/emails).
- Dedicated test logins for Organizer and Scorer (rotate/delete after trial).

### Task Script & Expected Results

| Role | Task | Expected Unassisted Result |
|---|---|---|
| **Organizer** | 1. Open Auction → Chitthi draw, set up owners & captains, run 1 physical or digital draw reveal, save assignments. | Completes reveal and understands saving vs closing discards unfinished selections. |
| **Organizer** | 2. Start auction, place bids, sell 2 players, view squads & remaining purses. | Clearly sees current bid, winning team, purse balance, and role limits. |
| **Organizer** | 3. Review and approve a scorer's ball correction request. | Finds pending correction, understands before/after impact, approves confidently. |
| **Scorer** | 4. Sign in on phone, select toss/lineup, score 1 full over (dot, 1, 4, wide, catch with fielder credit, stumping with keeper credit). | Enters balls quickly with one thumb; finds fielder/keeper picker without confusion. |
| **Scorer** | 5. Submit a correction proposal for a mis-scored ball. | Locates ball history, enters reason, submits request cleanly. |
| **Team Owner** | 6. Scan owner draw QR on phone and draw slip; then open Viewer link to check squad. | Understands single-use draw prompt and verifies result on big screen/viewer portal. |
| **Viewer** | 7. Enter viewer code or scan QR, navigate live score, commentary, standings, awards/leaders, squad detail, and player profile. | Finds match score, NRR/standings, and a player's stats quickly on a 360 px screen with no horizontal scrolling. |

### Evidence to Capture
For each participant and task:
- [ ] Role, device/OS/browser, familiarity level (new / returning).
- [ ] Completion status: `Pass (unassisted)` / `Pass (with hint)` / `Fail`.
- [ ] Time taken (approximate).
- [ ] Exact quote or description of every hesitation, misclick, unclear label, or layout issue.
- [ ] Top 3 usability fixes prioritized (`Blocker` / `Major` / `Minor`).
- [ ] Accessibility observations (tap target size, readability outdoors/bright screen, keyboard/screen-reader issues if tested).

### Cleanup
- Delete temporary test logins or tear down the isolated `bolibazz-drill` stack (`docker compose down -v`).
- Anonymize participant notes before adding summary findings to [ROLE_REVIEW.md](../ROLE_REVIEW.md) and [TEST_REPORT.md](../TEST_REPORT.md).
- Update [FINAL_REVIEW.md](../FINAL_REVIEW.md) with real outcomes — keep **Hold production release** until owner signs off.
