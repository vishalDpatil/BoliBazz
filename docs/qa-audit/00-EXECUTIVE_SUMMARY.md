# BoliBazz QA Audit — Executive Summary

Status: **In progress / provisional**  
Audit start: 2026-12-20  
Scope: repository, requirements, automated tests, build configuration and runtime discovery.

## Current verdict

**Not ready for production approval based on the evidence currently available.** The complete staging auction and tournament simulation now pass, as do bounded concurrency/SSE, restart recovery, backup/restore, bounded database outage/recovery, frontend build/lint evidence, scorer-console checks, a full isolated organizer browser rehearsal, an active-match scorer API rehearsal, and a 114-check Playwright matrix across Chromium, Firefox and WebKit. Remaining release gates are physical browser/device and screen-reader coverage, broader failure-injection coverage, off-site backup verification, and production deployment controls. The live Docker/browser pass previously confirmed and fixed one public viewer defect; this pass fixed a WCAG contrast defect.

## Confirmed evidence so far

- Docker Compose deployment is running with healthy `app` and `db` containers at `http://localhost:8080` after elevated engine access was granted.
- Flyway validated and applied 12 migrations to PostgreSQL 17.12 on the clean database.
- The repository contains 173 controller mapping annotations, 142 apparent frontend `path:`/route references, and 149 acceptance criteria in the requirements package.
- The frontend declares organizer, scorer, viewer, registration and big-screen routes in `web/src/App.tsx`.
- The project includes substantial Java unit/integration test coverage and separate `e2e` and `api-tests` directories; the full Maven suite and frontend tests/lint now have fresh passing evidence.
- A focused backend run passed 68/68 tests across rules, scoring outcomes, standings and qualification outlook.
- The full Maven suite includes fresh security/ownership/viewer/scorer coverage; SSE disconnects during test teardown still emit noisy framework logs but do not fail tests.
- Browser evidence: organizer login, first-run password setup, tournament creation, setup save, six team renames, public viewer overview and empty-state viewer routes were executed.
- Confirmed defect `BUG-VIEW-001`: pre-auction public Auction and Big Screen pages stay on `Loading…` because the viewer auction API returns HTTP 404.
- Connected staging rehearsal evidence: 48 players registered/approved, full auction completed with Round-2 automatic allocation, 16 matches scored to Official, final winner verified, and viewer standings/privacy checks passed.
- The supplied Compose file uses PostgreSQL 17, a Spring Boot application on port 8080, named volumes, health checks and a non-root runtime image. It also contains development-default credentials and `BOLIBAZZ_SECURE_COOKIES=false` defaults; production suitability requires environment-specific verification.

## Blockers

1. Docker engine access is required for the requested connected deployment audit.
2. A browser session and safe test environment are required before creating the requested tournament data or claiming end-to-end results.

## Ratings

Ratings remain **not yet assigned** where live evidence is required. Any later numerical score will be explicitly marked provisional if coverage remains incomplete.

