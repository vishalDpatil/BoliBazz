# Module 7 – Docker Compose Staging Rehearsal & Backup/Restore Drill

Date: 2026-12-17  
Status: **Rehearsal & backup/restore drill passed locally on Windows Docker Desktop (`29.10.2`)**  
Related: [Decision log](../decision-log.md) · [01-platform-and-hosting-options.md](01-platform-and-hosting-options.md) · [02-technical-architecture-and-cost.md](02-technical-architecture-and-cost.md) · [15-module-8-production-readiness.md](15-module-8-production-readiness.md)

---

## 1. Staging Stack & Build Verification

The full production-like container stack defined in [docker-compose.yml](../../docker-compose.yml) and [Dockerfile](../../Dockerfile) was built and started locally:

- **Database (`db`)**: `postgres:17-alpine` with persistent volume `bolibazz_pgdata` and `pg_isready` healthcheck.
- **Application (`app`)**: Multi-stage build (`eclipse-temurin:21-jdk` builder → `eclipse-temurin:21-jre` runtime) packaging the React 19 Vite bundle inside `bolibazz-app-0.1.0-SNAPSHOT.jar` (Spring Boot 4.2.0), with Flyway `V001`–`V011` applied cleanly on startup.
- **Build & startup**: `docker compose up -d --build` completed in `4m11s` (`55.0s` Maven/Vite build inside Docker), and `http://localhost:8080/login` returned `200 OK`.

### Staging Findings & Configuration Notes

1. **Registration rate limiter behind a reverse proxy (`ClientAddress.of`)**:
   - `RegistrationController` enforces `registrationLimiter` (default `5` submissions/minute per client IP via `bolibazz.registration.max-submissions-per-minute`).
   - Behind Caddy in public staging/production, `server.forward-headers-strategy=native` must be enabled so `request.getRemoteAddr()` resolves each player's real IP rather than Caddy's Docker bridge IP (otherwise 48 players would share one IP and hit `429 RATE_LIMITED`).
   - For single-IP automated rehearsals against `docker-compose.yml`, `BOLIBAZZ_REGISTRATION_MAX_SUBMISSIONS_PER_MINUTE` is now exposed in `docker-compose.yml` (defaulting to `5` when unset).
2. **Windows PowerShell backup/restore wrappers**:
   - Added [scripts/backup-db.ps1](../../scripts/backup-db.ps1) and [scripts/restore-db.ps1](../../scripts/restore-db.ps1) alongside [scripts/backup-db.sh](../../scripts/backup-db.sh) and [scripts/restore-db.sh](../../scripts/restore-db.sh) so the backup/restore drill runs natively on Windows without requiring `bash` or `gzip` in `PATH`.

---

## 2. Full 48-Player Tournament Rehearsal (`e2e/journeys/module7_rehearsal.py`)

Executed [e2e/journeys/module7_rehearsal.py](../../e2e/journeys/module7_rehearsal.py) against `http://localhost:8080` (`Module 7 Staging Cup 2026`, `LEAGUE_PLAYOFFS` / `TOP2`, 6 teams × 8 players, 2 overs/side):

| Phase | Verified Behavior | Result |
|---|---|---|
| Registration & Approval | 48 players (16 `BATSMAN`, 16 `BOWLER`, 16 `ALL_ROUNDER`) registered, payment-verified, and approved | **6.0s** |
| 48-Player Auction & Round 2 Auto-Sales | 42 players sold via Round 1 bidding; 6 players (2 per role) left unsold in Round 1 → `ROUND_2_STARTED` → 6 `AUTOMATIC_SALE` events placed all remaining players (`totalSquadPlayers = 48`) | **9.8s** |
| Fixtures, Live Correction & Official Results | 15 league matches + Final (`16` matches total) scored with locked lineups; Match 1 included a live ball correction (propose + organizer approve) before scorecard submit & Official confirmation | **25.1s** |
| Public Viewer Portal & Privacy | `/api/v1/viewer/{code}/standings`, `/standings/detail`, `/outlook`, `/leaderboards` verified for all 6 teams (`30` team-matches played); zero private fields (`phone`, `registrationFee`, `refund`, `pendingApplicants`) present | **Pass** |

Total end-to-end rehearsal runtime: **25.41s** (`tid = 01a282bf-8c58-7759-8b92-05d73b3c3c0b`, `viewerCode = ZA37TUKJ`).

---

## 3. Backup & Restore Drill

Verified against the live `bolibazz-db-1` PostgreSQL 17 container immediately after the 48-player rehearsal:

1. **Backup**:
   - Command: `.\scripts\backup-db.ps1`
   - Output: `.\backups\bolibazz-20261217T064551Z.sql.gz` (`235,009` bytes).
2. **Simulated Data Loss**:
   - Command: `docker compose exec -T db psql -U bolibazz -d bolibazz -c "TRUNCATE tournament CASCADE;"`
   - Verified `tournament` row count dropped from `1` to `0`.
3. **Restore**:
   - Command: `.\scripts\restore-db.ps1 .\backups\bolibazz-20261217T064551Z.sql.gz` (`psql -v ON_ERROR_STOP=1`).
   - Verified zero SQL errors and `tournament` row count restored to `1`.
4. **Post-Restore Application Integrity Check**:
   - Command: `python e2e/journeys/module7_rehearsal.py --mode verify --tid 01a282bf-8c58-7759-8b92-05d73b3c3c0b --viewer-code ZA37TUKJ`
   - Result: `POST-RESTORE VERIFY OK` — confirmed all `48` squad players, `6` Round 2 automatic sales, `16` `OFFICIAL` matches, and 6-team public viewer standings (`Mumbai Mavericks` 10 pts / +5.0 NRR down to `Hyderabad Hawks` 0 pts / -5.0 NRR) matched pre-backup state.

---

## 4. Open Decision C-58: Free Subdomain Provider Recommendation (For Owner Approval)

Under [C-58](../decision-log.md), BoliBazz uses a **free dynamic-DNS subdomain** pointing at the Oracle Always Free VM with automatic HTTPS via Caddy + Let's Encrypt (and bare IP + Let's Encrypt IP certificate as fallback; no paid domain).

| Provider | Recurring Cost | Renewal / Expiry Catch | Let's Encrypt Compatibility | Verdict |
|---|---|---|---|---|
| **DuckDNS** (`<name>.duckdns.org`) | **₹0** | None — no 30-day confirmation emails; simple HTTPS token update via cron | Good — works with Caddy HTTP-01 (`duckdns.org` is on the Public Suffix List, so each subdomain has its own rate-limit bucket) | **Recommended** |
| **No-IP** (`*.ddns.net`) | ₹0 | Requires manual email/portal confirmation **every 30 days** or hostname expires | Good | Not recommended (expiry risk before match day) |
| **FreeDNS (afraid.org)** | ₹0 | Community-shared root domains | Shared root domains can hit Let's Encrypt's 50 certs/week limit across unrelated users | Not recommended |
| **Bare IP + IP cert** | ₹0 | Harder to share on WhatsApp; short-lived IP certs | Supported by Let's Encrypt, fallback only | Keep as fallback |

### Owner Approval Request

- **Recommendation**: Approve **DuckDNS** (e.g., `bolibazz.duckdns.org` for production and `bolibazz-stg.duckdns.org` for staging) to close **C-58** before any public staging or production deployment (`AGENTS.md` #9).
- **Action needed**: Owner confirmation of the chosen subdomain names and DuckDNS account ownership prior to provisioning the Oracle Always Free VM.
