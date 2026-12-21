# BoliBazz

[![CI](https://github.com/vishalDpatil/BoliBazz/actions/workflows/ci.yml/badge.svg)](https://github.com/vishalDpatil/BoliBazz/actions/workflows/ci.yml)

Mobile-friendly PWA for local box-cricket tournaments. Requirements and design live in `docs/`.

Current state: **Modules 1–6** are implemented (see `docs/planning/development-tracker.md` for milestone status):
- **Module 1 — Ownership and setup** (accepted): accounts, tournaments, impact preview, teams/logos, price groups, viewer code, registration link, scorer login, archive/delete, PWA.
- **Module 2 — Registration and payments**: public registration, fee verification, approvals, withdrawals, and refunds ledger.
- **Module 3 — Auction and squads**: live bidding, undo, purse/top-ups, auto-assignment, Big Screen display, and squad management.
- **Module 4 — Fixtures and lineups**: fixture generation, scheduling, playing XI/lineups, and replacement eligibility.
- **Module 5 — Scoring and corrections**: ball-by-ball live scoring, Super Over, suspend/resume, and organizer correction review.
- **Module 6 — Viewer portal and standings**: live SSE updates, standings/NRR, qualification outlook, leaderboards, and PDF/XLSX/PNG exports.

## What you need

- JDK 21 (Temurin). Nothing else: Maven, Node and PostgreSQL are downloaded automatically by the build.
- Internet access on the first run (downloads dependencies, Node 22 and PostgreSQL 17 binaries).

## Start locally

From this folder:

| Windows (PowerShell or cmd) | macOS / Linux |
|---|---|
| `.\mvnw.cmd -pl app spring-boot:test-run` | `./mvnw -pl app spring-boot:test-run` |

Then open <http://localhost:8080>.

Convenience wrappers are available for common tasks:

| Task | Windows | macOS / Linux |
|---|---|---|
| Start locally | `.\scripts\dev.ps1` | `./scripts/dev.sh` |
| Run all verification | `.\scripts\test.ps1` | `./scripts/test.sh` |
| Lint and typecheck web | `.\scripts\lint.ps1` | `./scripts/lint.sh` |
| Start Docker Compose | `.\scripts\docker-up.ps1` | `./scripts/docker-up.sh` |

- First sign-in: username `admin`, password `change-me-first`. You'll be asked to set your own password.
- Data is kept between runs in `app/.local-data/postgres` (embedded PostgreSQL on port 54329, no Docker needed).
  Delete that folder to start from scratch.
- Viewer page: <http://localhost:8080/v> (enter the code from the tournament's **Access** tab).
- Swagger UI (test every endpoint without the screens, C-54): <http://localhost:8080/swagger-ui>
- Different admin login on first start: set `BOLIBAZZ_ADMIN_USERNAME` and `BOLIBAZZ_ADMIN_INITIAL_PASSWORD` before
  the first run.

- Scorer sign-in: the "I'm a scorer" tab on the sign-in page (create the scorer login under a tournament's **Access** tab).
- If a previous run was closed hard, the next start reuses or cleans up the local database automatically.

## API journey with Bruno (C-54)

`api-tests/` is a [Bruno](https://www.usebruno.com) collection: sign in, create a tournament, preview and save 8 teams,
read it as a viewer, create the scorer login. With the app running:

```
cd api-tests
npx @usebruno/cli run --env local --env-var password=<your admin password>
```

## Run with Docker Compose

For a production-like local or staging run with PostgreSQL 17:

```bash
docker compose up --build -d
```

- App runs on `http://localhost:8080` (configurable via `BOLIBAZZ_PORT`).
- Set `BOLIBAZZ_DB_PASSWORD` and `BOLIBAZZ_SECURE_COOKIES=true` behind HTTPS in staging/production.
- Backup / restore PostgreSQL: `./scripts/backup-db.sh` and `./scripts/restore-db.sh <file.sql.gz>`.

## Run the tests

| Windows | macOS / Linux |
|---|---|
| `.\mvnw.cmd verify` | `./mvnw verify` |

Unit tests plus integration tests against a real PostgreSQL over real HTTP (sessions, CSRF, cookies).
Add `-Dskip.web=true` to skip the React build when you only change Java.

## Faster screen work

Run the app as above, then in `web/`: `npm install` and `npm run dev`, and open <http://localhost:5173>
(API calls are proxied to 8080).

## End-to-end & smoke scripts (`e2e/`)

Playwright browser journeys and zero-dependency HTTP smoke scripts live in `e2e/` (for example `e2e/smoke/smoke_module2.py`, `e2e/smoke/smoke_module5.py`, `e2e/journeys/module5_journey.py`). Set `BASE` (defaults to `http://localhost:8080`) when running against a non-default port:

```
BASE=http://localhost:8080 python e2e/smoke/smoke_module5.py
```

See [e2e/README.md](e2e/README.md) for browser installation, rehearsal scripts, and output rules.

## Layout

```
app/        Spring Boot API, security, services, repositories and Flyway migrations
web/        React + TypeScript + Vite frontend, built into the app JAR
docs/       requirements, architecture, operations, QA evidence and research ([index](docs/README.md))
api-tests/  Bruno REST collection for repeatable API journeys
e2e/        Playwright browser journeys, HTTP smoke checks and rehearsals
scripts/    Cross-platform development, test, Docker and database helpers
```

For the detailed repository map, see [docs/README.md](docs/README.md) and [docs/qa-audit/README.md](docs/qa-audit/README.md).

## Contributing and security

See [CONTRIBUTING.md](CONTRIBUTING.md) for development rules and verification commands. Report suspected vulnerabilities privately according to [SECURITY.md](SECURITY.md); do not open a public issue with sensitive details.

## License

No software license has been selected for this repository yet. Until the owner adds one, do not assume that the code may be reused or redistributed.
