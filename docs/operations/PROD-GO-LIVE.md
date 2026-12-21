# BoliBazz — Production Go-Live Runbook

> **Status:** **Not production-ready.** The local build and automated suites pass, but documented acceptance gaps and a live staging rehearsal remain open. Public or production deployment still requires the separate approvals in `AGENTS.md` #9.  
> **See also:** [15-module-8-production-readiness.md](../architecture/15-module-8-production-readiness.md) for the full architecture, Flyway migration inventory (`V001`–`V012`), and rollback design.

---

## 1. Pre-Go-Live Verification Summary

| Check | Status | Notes |
|---|---|---|
| Full Maven verify (`.\mvnw.cmd -B verify`) | **Passed** | **372/372** backend unit/integration tests + `npm ci` + `npm run build` + JAR package; local run 2026-12-21, JDK 25 compiling Java 21 release |
| Frontend tests (`vitest run`) | **Passed** | **9/9** tests; local run 2026-12-18 |
| Frontend lint (`eslint src`) | **Passed** | 0 errors |
| Docker backup/restore drill (`postgres:17-alpine`) | **Passed** | Fresh backup decompressed and restored into an isolated probe database; 15 tournaments restored |
| Docker `HEALTHCHECK` (`Dockerfile`) | **Configured and exercised** | Probes `/` (`200 OK`) instead of the authenticated `/api/v1/auth/me`; app and database containers recovered after controlled restarts |
| Docker Swagger default (`docker-compose.yml`) | **Hardened** | `BOLIBAZZ_SWAGGER_ENABLED` defaults to `false` |
| Security headers (`SecurityConfig.java`) | **Hardened** | `Referrer-Policy: no-referrer`, `X-Content-Type-Options: nosniff`, cookie-to-header CSRF |

### Remaining Live-Environment Item
- **Reverse Proxy IP Forwarding**: If running behind Caddy/Nginx, set `SERVER_FORWARD_HEADERS_STRATEGY=native` so `ClientAddress.of(request)` (per-device lockout and rate limiting) uses the real client IP rather than the proxy container IP.

### Open Release Blockers
- The acceptance test file `app/src/test/java/com/bolibazz/scoring/CorrectionAcceptanceIT.java` explicitly marks playoff reseeding/fixed qualification messaging, unresolved playoff reasons, abandoned knockout advancement, lineup-locked replacements, and pairs-only run counting as not implemented. Verify and close these cases before production use.
- Browser testing is partially complete: the public viewer matrix covered Chromium, Firefox and WebKit at desktop, tablet and mobile sizes with 27 route checks, zero axe violations, no overflow and manifest discovery. Organizer/scorer browser journeys remain blocked until valid local credentials are supplied.
- Controlled app restart, database outage/recovery, isolated backup/restore and public viewer checks passed locally. Physical devices, real screen readers, manual Safari/iOS, off-site backup delivery, broader infrastructure failure drills and owner operational approval remain open release gates.

---

## 2. Production Environment (`.env`)

Create a root-only `.env` file (`chmod 600 .env`) alongside `docker-compose.yml`:

```env
# Database
BOLIBAZZ_DB_USER=bolibazz
BOLIBAZZ_DB_PASSWORD=<STRONG_RANDOM_DB_PASSWORD>

# App & Networking
BOLIBAZZ_PORT=127.0.0.1:8080
BOLIBAZZ_PUBLIC_BASE_URL=https://bolibazz.example.com
BOLIBAZZ_SECURE_COOKIES=true
BOLIBAZZ_SWAGGER_ENABLED=false
SERVER_FORWARD_HEADERS_STRATEGY=native

# Initial Platform Admin (rotate immediately on first login!)
BOLIBAZZ_ADMIN_USERNAME=admin
BOLIBAZZ_ADMIN_INITIAL_PASSWORD=<STRONG_ONE_TIME_ADMIN_PASSWORD>

# Rate Limiting
BOLIBAZZ_REGISTRATION_MAX_SUBMISSIONS_PER_MINUTE=5

# Optional: enables Admin permanent tournament delete (C-64)
# BOLIBAZZ_BACKUP_COMMAND=pg_dump --format=custom --file={file} postgresql://bolibazz:<PASS>@db:5432/bolibazz
```

> [!IMPORTANT]
> Never commit `.env` to git. Ensure `BOLIBAZZ_PORT` binds to `127.0.0.1:8080` (or internal network) so all public traffic passes through your TLS reverse proxy.

---

## 3. Reverse Proxy (Caddy Example)

Caddy automatically provisions Let's Encrypt TLS and supports Server-Sent Events (`/api/v1/viewer/*/stream`) out of the box:

```caddyfile
bolibazz.example.com {
    encode gzip zstd
    reverse_proxy 127.0.0.1:8080 {
        flush_interval -1
    }
}
```

- `flush_interval -1` ensures SSE live updates (`TOURNAMENT_EVENT` and 25s heartbeats) are streamed immediately without buffering.

---

## 4. Go-Live Steps

1. **Pre-flight backup** (if upgrading an existing DB):
   ```bash
   ./scripts/backup-db.sh
   ```
2. **Build and start containers**:
   ```bash
   docker compose up -d --build
   ```
3. **Watch startup & Flyway migrations (`V001`–`V012`)**:
   ```bash
   docker compose logs -f app
   ```
   Confirm `Started BoliBazzApplication` and `Successfully applied 11 migrations` (or `Schema "public" is up to date`).
4. **Rotate admin password immediately**:
   - Open `https://bolibazz.example.com`
   - Sign in with `BOLIBAZZ_ADMIN_USERNAME` / `BOLIBAZZ_ADMIN_INITIAL_PASSWORD`
   - Complete the forced password change (`mustChangePassword`) with a strong passphrase.
5. **Post-deploy smoke checks**:
   - `curl -fsS -I https://bolibazz.example.com/` → `200 OK` with `Referrer-Policy: no-referrer` and `X-Content-Type-Options: nosniff`.
   - `curl -s -o /dev/null -w "%{http_code}\n" https://bolibazz.example.com/swagger-ui/index.html` → `404` (Swagger disabled).
   - `curl -s -o /dev/null -w "%{http_code}\n" https://bolibazz.example.com/api/v1/auth/me` → `401` (`UNAUTHENTICATED`, sets `XSRF-TOKEN` cookie with `Secure`).
   - Verify `docker compose exec -T db pg_isready -U bolibazz -d bolibazz` exits `0`.

---

## 5. Backup, Restore & Rollback

- **Daily DB backup**: Schedule `./scripts/backup-db.sh` via cron/systemd timer and copy dumps off-host.
- **Restore drill**: Test `./scripts/restore-db.sh <dump-file>` against a staging container before tournament day.
- **Rollback**:
  1. `docker compose down`
  2. Restore pre-deploy DB dump if a new Flyway migration was applied (`./scripts/restore-db.sh <pre-deploy-dump>`).
  3. Deploy the previous known-good image tag and run `docker compose up -d`.
