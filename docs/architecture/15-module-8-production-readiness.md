# BoliBazz – Module 8: Production Readiness, Monitoring, Rollback, and Go-Live Checklist

Version: 0.1  
Date: 2026-12-17  
Status: **Pre-go-live documentation only — NO deployment executed (per `AGENTS.md` #9, public staging and production deployments each require explicit owner approval).**

> **Verification note.** Every file path, property, environment variable, volume, healthcheck, and migration listed in this document was directly inspected in:
> - `app/src/main/resources/application.properties`
> - `app/pom.xml`
> - `docker-compose.yml`
> - `Dockerfile`
> - `scripts/backup-db.sh` and `scripts/restore-db.sh`
> - `app/src/main/resources/db/migration/V001__identity.sql` through `V011__applicant_jersey_size.sql`
> - `app/src/main/java/com/bolibazz/shared/SecurityConfig.java`, `AppConfig.java`
> - `app/src/main/java/com/bolibazz/identity/AuthController.java`, `AdminBootstrap.java`
> - `app/src/main/java/com/bolibazz/tournament/DatabaseBackup.java`, `LifecycleService.java`, `TournamentService.java`
> - `.github/workflows/ci.yml`
> - `docs/architecture/02-technical-architecture-and-cost.md`, `05-development-plan.md`, and `docs/planning/development-tracker.md`

---

## 1. Verified Runtime Configuration, Environment Variables & Volumes

### 1.1 Environment Variables (`application.properties`, `docker-compose.yml`, `Dockerfile`, Java)

| Variable | Default in `application.properties` / Java | Default in `docker-compose.yml` | Production Requirement |
|---|---|---|---|
| `BOLIBAZZ_DB_URL` | `jdbc:postgresql://localhost:5432/bolibazz` | `jdbc:postgresql://db:5432/bolibazz` | Point to production PostgreSQL (`db:5432/bolibazz` in Compose) |
| `BOLIBAZZ_DB_USER` | `bolibazz` | `bolibazz` | Non-default DB user or strong credentials in root-only `.env` |
| `BOLIBAZZ_DB_PASSWORD` | *(empty)* | `bolibazz-local-dev` | **Must** be overridden with a strong secret in production `.env` |
| `BOLIBAZZ_PORT` | `8080` (Spring Boot default) | `8080` (`${BOLIBAZZ_PORT:-8080}:8080`) | Bind behind Caddy/reverse proxy (e.g., `127.0.0.1:8080:8080`) |
| `BOLIBAZZ_SECURE_COOKIES` | `true` | `false` | **Must be `true`** in production over HTTPS (`SESSION` cookie `HttpOnly; SameSite=Lax; Secure`) |
| `BOLIBAZZ_PUBLIC_BASE_URL` | `http://localhost:8080` | `http://localhost:8080` | **Must** be set to the public `https://<domain>` URL (used for registration/viewer links) |
| `BOLIBAZZ_SWAGGER_ENABLED` | `true` | *(inherits `true`)* | **Must be `false`** in production (disables `/v3/api-docs` and `/swagger-ui`) |
| `BOLIBAZZ_ADMIN_USERNAME` | *(empty — skips bootstrap)* | `admin` | Set for initial bootstrap; rotate/manage via Admin UI after first login |
| `BOLIBAZZ_ADMIN_INITIAL_PASSWORD` | *(empty — skips bootstrap)* | `change-me-first` | **Must** be changed from default before first boot and rotated on first sign-in |
| `BOLIBAZZ_EXPORT_DIR` | `exports` | `/app/exports` (from `Dockerfile`) | Persisted via `bolibazz_exports` volume |
| `BOLIBAZZ_BACKUP_DIR` | `backups` | `/app/backups` (from `Dockerfile`) | Persisted via `bolibazz_backups` volume |
| `BOLIBAZZ_BACKUP_COMMAND` | *(empty — refuses permanent delete)* | *(unset)* | Required if permanent tournament delete (`C-64`) is enabled, e.g. `pg_dump --format=custom --file={file} <url>` (ensure `postgresql-client` is available if run inside container) |
| `JAVA_OPTS` | *(unset)* | `-XX:MaxRAMPercentage=75.0` (from `Dockerfile`) | On 6 GB Oracle VM, pin heap/GC bounds explicitly if sharing VM with Postgres/Caddy |

Additional static/property-backed settings in `application.properties` and `AppConfig.java`:
- Session timeout: `spring.session.timeout=12h`, `server.servlet.session.timeout=12h`, `spring.session.jdbc.initialize-schema=never` (schema managed by Flyway `V001`).
- Rate limits: `bolibazz.viewer.max-failures-per-minute=20`, `bolibazz.auth.max-sign-ins-per-minute=20`, `bolibazz.registration.max-submissions-per-minute=5`.
- Upload limits: `spring.servlet.multipart.max-file-size=6MB`, `spring.servlet.multipart.max-request-size=6MB`, `server.tomcat.max-swallow-size=10MB` (allows `422 LOGO_TOO_BIG` instead of socket reset).
- Static caching: `spring.web.resources.cache.cachecontrol.no-cache=true`.
- Error handling: `server.error.include-stacktrace=never`.

### 1.2 Docker Volumes & Healthchecks (`docker-compose.yml` & `Dockerfile`)

| Service | Image / Build | Volumes | Current Healthcheck |
|---|---|---|---|
| `db` | `postgres:17-alpine` | `bolibazz_pgdata:/var/lib/postgresql/data` | `pg_isready -U ${BOLIBAZZ_DB_USER:-bolibazz} -d bolibazz` (`interval: 10s`, `timeout: 5s`, `retries: 5`) |
| `app` | Multi-stage `eclipse-temurin:21-jdk` → `eclipse-temurin:21-jre` (`/app/bolibazz.jar`, non-root user `bolibazz`, port `8080`) | `bolibazz_exports:/app/exports`<br>`bolibazz_backups:/app/backups` | `Dockerfile`: `curl -fsS http://localhost:8080/` (`interval: 30s`, `timeout: 5s`, `start-period: 45s`, `retries: 3`) |

> [!NOTE]
> The current root-path healthcheck succeeds when the SPA root returns HTTP 200. Actuator is not installed and no dedicated readiness/liveness endpoints are exposed. The root probe confirms HTTP reachability only; it does not establish database readiness.

---

## 2. Release Evidence Checklist

All items below must be verified and recorded before requesting owner approval for production.

### 2.1 Build & Automated Test Evidence
- [x] **Local verification (2026-12-18)**: `.\mvnw.cmd -B verify` passed on JDK 25 compiling Java 21 release; 371 backend tests, zero failures/errors/skips, frontend `npm ci` + `npm run build`. Frontend Vitest passed 9/9 and ESLint passed. This is local evidence, not a CI run or browser E2E run.
- [x] **Backend unit & integration suites**: All rules-engine unit tests and embedded PostgreSQL integration tests pass (confirming Module 1–6 suites, `ApiContractIT`, `SecurityHardeningIT`, and `npm run build` / `tsc -b` inside `frontend-maven-plugin`).
- [ ] **Load & performance evidence (Module 7)**:
  - [x] 800-player auction allocation & bid throughput test (`C-63` / `P-40`: `Auction800PlayerLoadTest` & `AuctionLoad800PlayersIT`) verified and passing.
  - [x] 32-team qualification outlook timing test (`E-52`: `StandingsAndOutlookIT`) verified and passing.
  - [ ] Staging full-tournament rehearsal (`docs/architecture/14-module-7-staging-rehearsal.md`) completed against live staging host.
- [x] **Backup/restore drill evidence**: `scripts/backup-db.ps1` and `scripts/restore-db.ps1` executed cleanly against Dockerized `postgres:17-alpine` (`bolibazz-db-1`) with post-restore data integrity verified (`RESTORED_VALUE=backup-ok`).

### 2.2 Security & Privacy Evidence
- [x] **Role & route isolation (`SecurityConfig.java`)**:
  - `/api/v1/admin/**` → `ROLE_ADMIN`
  - `/api/v1/tournaments/**`, `/api/v1/templates/**` → `ROLE_ORGANIZER` (enforced via `TournamentService.owned(...)`, returning `404` on cross-tenant access per `BR-ACC-02`)
  - `/api/v1/scorer/**` → `ROLE_SCORER` (scoped to single tournament via `ScorerUser`)
  - `/api/v1/viewer/**`, `/api/v1/register/**` → public read-only / registration
- [x] **Privacy allow-list**: Viewer privacy integration tests (`PublicAuctionPrivacyIT`, `PublicFixturesPrivacyIT`, `PublicScoringPrivacyIT`) pass; no contact details, INR fees/refunds, pending applicants, registration tokens, or top-up cash records are exposed.
- [x] **CSRF, Idempotency & Concurrency**:
  - Cookie-to-header CSRF (`XSRF-TOKEN` → `X-XSRF-TOKEN`) active for all authenticated writes (`SecurityConfig.java` line 29).
  - `Idempotency-Key` enforced on creates; `If-Match: <version>` enforced on updates.
- [ ] **Production hardening flags**:
  - [x] `BOLIBAZZ_SECURE_COOKIES=true` (default in `application.properties`, set in `.env` for HTTPS prod)
  - [x] `BOLIBAZZ_SWAGGER_ENABLED=false` (default in `docker-compose.yml`)
  - [x] `server.error.include-stacktrace=never` (`application.properties`)
  - [ ] `BOLIBAZZ_ADMIN_INITIAL_PASSWORD` rotated on first sign-in on the live server.

### 2.3 Flyway Migration Evidence (`V001`–`V011`)
Verify `spring.flyway.locations=classpath:db/migration` applies cleanly on both an empty database and an existing database, with all 11 migrations recorded in `flyway_schema_history`:

| Migration | Scope (Verified) |
|---|---|
| `V001__identity.sql` | `app_user`, `spring_session`, `spring_session_attributes` |
| `V002__tournament.sql` | `tournament`, `tournament_rules`, `team` |
| `V003__audit_idempotency.sql` | `audit_log`, `idempotency_key` |
| `V004__module1_rest.sql` | `image`, `team.logo_image_id`, `price_group`, `scorer_login`, `settings_template`, `tournament_tombstone` |
| `V005__per_device_lockout.sql` | Drops DB lockout columns from `app_user` and `scorer_login` (moved to per-device `FailureRateLimiter`) |
| `V006__applicants_and_refunds.sql` | `applicant`, `refund`, `price_group` composite FK constraint |
| `V007__auction.sql` | `auction`, `auction_lot`, `auction_bid`, `squad_member`, `purse_entry`, `topup_activation`, `auction_event` |
| `V008__fixtures_and_lineups.sql` | `match`, `match_lineup` |
| `V009__scoring_and_corrections.sql` | `delivery`, `correction_request`, `super_over`, `match` scoring columns, drops `idempotency_key_actor_id_fkey` |
| `V010__module6_viewer_standings.sql` | `match.official_snapshot`, `tournament.event_seq`, `standings_draw`, `tournament_event` |
| `V011__applicant_jersey_size.sql` | `applicant.jersey_size` (`VARCHAR(8) DEFAULT 'M'`) |

---

## 3. Monitoring & Healthcheck Runbook

### 3.1 Current Endpoints & Healthchecks
| Check | Target | Expected Result | Notes |
|---|---|---|---|
| **PostgreSQL readiness** | `docker compose exec -T db pg_isready -U bolibazz -d bolibazz` | Exit `0` (`accepting connections`) | Configured in `docker-compose.yml` |
| **App HTTP reachability (current)** | `curl -fsS http://localhost:8080/` | `200 OK` (SPA `index.html`) | Public static root; works without auth |
| **Docker `HEALTHCHECK` (current)** | `curl -fsS http://localhost:8080/` | `200 OK` when the app serves the SPA | HTTP reachability only; not database readiness |
| **Spring Actuator** | `/actuator/health`, `/actuator/prometheus` | **Not currently enabled** | `spring-boot-starter-actuator` is absent from `app/pom.xml` |

### 3.2 Healthcheck & Actuator Options
The Docker image already probes the unauthenticated SPA root (`/`) and receives HTTP 200. This is a basic HTTP reachability check. Actuator is optional; add it if hosting requires dependency-aware readiness/liveness or metrics, expose only the required endpoints, and keep detailed health data private. Do not use the authenticated `/api/v1/auth/me` endpoint as a health probe.

### 3.3 Logging & Infrastructure Monitoring
- **Application logs**: Spring Boot outputs structured console logs to stdout/stderr, captured by Docker. Configure Docker daemon or `docker-compose.yml` `logging` driver with JSON log rotation (`max-size: "10m"`, `max-file: "5"`) per `02-technical-architecture-and-cost.md` §8.3.
- **Sensitive data**: `server.error.include-stacktrace=never` is set; never log `BOLIBAZZ_DB_PASSWORD`, session cookies, or `X-XSRF-TOKEN`.
- **Reverse Proxy (Caddy)**: Ensure SSE endpoint `/api/v1/viewer/*/stream` has `flush_interval -1` so live auction/match events are not buffered.
- **Host/VM alarms (Oracle Always Free)**: Monitor VM CPU, memory (ensure steady usage >20% to avoid idle reclamation, heap bounded by `JAVA_OPTS`), disk usage on `bolibazz_pgdata`, and external uptime check against `https://<domain>/` (or `/actuator/health`).

---

## 4. Rollback & Recovery Steps

> [!CAUTION]
> **Flyway Append-Only Rule (`AGENTS.md` #6):**
> Never edit, delete, or rewrite a Flyway migration file (`V001`–`V011`) that has already run in staging or production. All schema rollbacks that undo a newly applied migration **must** restore the pre-deploy `pg_dump` backup; forward fixes **must** add a new migration (`V012__...sql`).

### 4.1 Mandatory Pre-Deploy Backup
Before any production container update or migration:
```bash
# Run from repository/deploy directory on the host
./scripts/backup-db.sh ./backups
```
Verify the resulting `./backups/bolibazz-<timestamp>.sql.gz` file exists and is non-empty (`ls -lh ./backups`).

### 4.2 Application-Only Rollback (No Incompatible Schema Change)
Use this when the new release failed healthchecks or introduced a runtime bug, and any Flyway migration in the release is backward-compatible with the previous JAR/image:
1. Stop the failing `app` container:
   ```bash
   docker compose stop app
   ```
2. Restore the previous image tag (or previous `bolibazz-previous.jar` / git release tag):
   ```bash
   # Example with tagged image or checked-out previous release tag
   docker compose up -d --no-deps app
   ```
3. Verify container health and logs:
   ```bash
   docker compose ps
   docker compose logs --tail=100 app
   curl -fsS http://localhost:8080/ >/dev/null
   ```

### 4.3 Full Rollback with Pre-Deploy `pg_dump` Restore (When Schema/Data Must Revert)
Use this when a release applied a new migration or corrupted data and you must revert both code and database:
1. **Stop `app` first** so no active requests, SSE streams, or Spring Session JDBC writes touch Postgres during restore:
   ```bash
   docker compose stop app
   ```
2. **Verify `db` is healthy**:
   ```bash
   docker compose exec -T db pg_isready -U "${BOLIBAZZ_DB_USER:-bolibazz}" -d bolibazz
   ```
3. **Restore the pre-deploy backup** using `scripts/restore-db.sh`:
   ```bash
   ./scripts/restore-db.sh ./backups/bolibazz-<pre-deploy-timestamp>.sql.gz
   ```
   *(Internally runs `gunzip -c <file> | docker compose exec -T db psql -U ${BOLIBAZZ_DB_USER:-bolibazz} -d bolibazz -v ON_ERROR_STOP=1`.)*
4. **Verify Flyway history & core tables** before starting `app`:
   ```bash
   docker compose exec -T db psql -U "${BOLIBAZZ_DB_USER:-bolibazz}" -d bolibazz -c "SELECT version, description, success FROM flyway_schema_history ORDER BY installed_rank;"
   ```
5. **Deploy the previous `app` version** and verify:
   ```bash
   docker compose up -d --no-deps app
   docker compose logs --tail=100 app
   ```

---

## 5. Go-Live Checklist & Explicit Owner Approval Gates

Per `AGENTS.md` #9 and `05-development-plan.md`, **no deployment to any public server may proceed without explicit owner approval**, and **production requires its own separate approval**.

### Gate 1 — Pre-Staging & Staging Rehearsal Approval
- [x] All Module 1–6 acceptance criteria (`AC-*`) have passing automated tests.
- [x] `Dockerfile` healthcheck (`/api/v1/auth/me` 401 issue) resolved and verified in local `docker compose up -d --build` (both `db` and `app` reported `healthy`, Section 4.1–4.3 rollback & restore drill verified).
- [ ] **Owner Approval #1 (Explicit):** Owner approves deploying to the **public staging** server and confirms the C-58 domain/subdomain choice.
- [ ] Module 7 staging rehearsal completed end-to-end (48-player auction, Round 2 auto-sales, corrections, Official results, 800-player load test, backup/restore drill).

### Gate 2 — Production Go-Live Approval
- [ ] All Section 2 Release Evidence items checked off and linked.
- [ ] Production `.env` verified (unique `BOLIBAZZ_DB_PASSWORD`, `BOLIBAZZ_SECURE_COOKIES=true`, `BOLIBAZZ_SWAGGER_ENABLED=false`, `BOLIBAZZ_PUBLIC_BASE_URL=https://<prod-domain>`, `BOLIBAZZ_ADMIN_INITIAL_PASSWORD` non-default).
- [ ] Pre-deploy `pg_dump` backup script tested and off-site copy (Oracle Object Storage / Google Drive) verified.
- [ ] Rollback target (previous release tag/image + pre-deploy dump) staged and ready.
- [ ] **Timing check:** Confirm **not** a match day (`02-technical-architecture-and-cost.md` §8.2).
- [ ] **Owner Approval #2 (Explicit & Separate):** Owner explicitly approves **production deployment** for the exact release commit/tag.

### Gate 3 — Post-Cutover Verification (Immediately After Deploy)
- [ ] `docker compose ps` shows both `db` and `app` as `healthy`.
- [ ] HTTPS certificate active via Caddy; `GET https://<prod-domain>/` returns `200 OK`.
- [ ] `GET https://<prod-domain>/swagger-ui` and `/v3/api-docs` are disabled (`BOLIBAZZ_SWAGGER_ENABLED=false`).
- [ ] Platform admin signs in, verifies `SESSION` cookie has `Secure; HttpOnly; SameSite=Lax`, and rotates initial password if first boot.
- [ ] Viewer portal smoke check + SSE `/api/v1/viewer/{code}/stream` live event delivery verified through Caddy.
