# Audit Progress Checklist

## Completed

- [x] Read repository `AGENTS.md`.
- [x] Read requirements package entry point, PRD, business rules and acceptance criteria inventory.
- [x] Inspected Compose and Dockerfile without modifying them.
- [x] Discovered frontend routes and backend controller mappings.
- [x] Checked repository status; worktree is untracked rather than a clean committed baseline.
- [x] Attempted Docker engine discovery.
- [x] Ran focused backend rule tests: 68 passed, 0 failed, 0 errors, 0 skipped.
- [x] Started focused security/ownership/viewer/scorer integration slice; application and migrations started successfully.
- [x] Verified Docker Engine access with elevated PowerShell: `docker version`, `docker ps`, `docker compose ps`, and localhost:8080 connectivity passed.
- [x] Verified live Compose health, application startup logs, Flyway v012, PostgreSQL readiness, and 30 public-schema tables.
- [x] Collected a 20-request local `/v` latency sample: all HTTP 200; min 8.1 ms, p50 9.4 ms, p95 22.8 ms, max 151.9 ms.
- [x] Browser-checked `/login` and `/v`; invalid viewer code displayed the expected user-facing alert with no browser console errors or warnings.
- [x] Started the clean Docker deployment, completed first-run admin password setup by the user, created isolated tournament `BoliBazz Audit Cup 2026`, saved setup, named six teams, and verified the public viewer routes.
- [x] Confirmed a public viewer empty-state defect: Auction and Big Screen remain on `Loading…` while `/api/v1/viewer/{code}/auction?afterSeq=0` returns HTTP 404 for a tournament with no auction yet.
- [x] Backend rule-test slice passed 172 tests with web build skipped: 0 failures, 0 errors, 0 skipped.
- [x] Public registration validation rejected a missing role with `Declare batting, bowling, or both.`; one synthetic batting applicant was submitted and appeared in organizer Applicants.
- [x] Auction readiness rejected an early start with `The pool must be exactly 48 approved players to start (currently 0).` and left the tournament in Pre-Auction.
- [x] Diagnosed and fixed `BUG-VIEW-001` in the public UI: typed pre-auction 404s now render a standby/empty state instead of indefinite loading; backend 404 semantics and isolation behavior are unchanged.
- [x] Focused backend regression slice rerun after the UI change: 31 tests passed, 0 failed, 0 errors, 0 skipped (`./mvnw.cmd -pl app '-Dskip.web=true' '-Dtest=*RulesTest,*Scoring*Test,*Standings*Test,*Qualification*Test' test`).
- [x] Rebuilt the Docker app image successfully: frontend `npm ci`, TypeScript build, Vite production build, Java compilation and JAR packaging all completed.
- [x] Restarted only the app service with the existing database/volumes; app and db are healthy and Flyway remains at schema 012.
- [x] Browser-verified `/v/ENGA69CP/auction` and `/v/ENGA69CP/big-screen`: both render `Auction has not started`; browser error/warning log is empty.
- [x] Elevated full `./mvnw.cmd verify`: frontend install/build succeeded; 372 Java tests passed, 0 failed, 0 errors, 0 skipped; reactor build succeeded.
- [x] Connected Module 7 rehearsal completed: 48 players approved, 48 allocated, 6 Round-2 automatic sales, 16 Official matches, final winner verified, viewer standings/privacy verified.
- [x] Ran the repository 800-player auction load test: 800 players seeded, auction start 166 ms, 48 bids averaging 37 ms (max 74 ms), 32 lots closed in 3.681 s, and 60 organizer/viewer state reads in 1.005 s; 1 test passed.
- [x] Restart/recovery check passed: app and database returned healthy, Flyway remained at v012, and the Module 7 viewer standings endpoint returned HTTP 200 after app restart.
- [x] Security sanity check passed: unauthenticated `/api/v1/me` returned 401, invalid login returned 403, and responses included `X-Content-Type-Options`, `X-Frame-Options`, `Referrer-Policy`, and no-cache headers.
- [x] Frontend container gate passed: 10 Vitest tests passed and ESLint exited 0 under Node 22.
- [x] Scorer browser flow passed: scorer sign-in, 16-fixture Match Center, championship result, and official scorecard/live-scorebug route loaded at the narrow browser viewport.
- [x] Bounded concurrency/SSE probe passed: 50/50 viewer reads and 10/10 SSE subscriptions returned successfully.
- [x] Fresh full `./mvnw.cmd verify` passed: frontend production build and 372 Java tests passed, 0 failures/errors/skips.
- [x] Active scorer API rehearsal passed on an isolated local tournament: scorer login/password setup, toss/live state, suspend/resume, valid `ONE` ball entry, and correction proposal; organizer view confirmed the pending correction and linked delivery.
- [x] Real Playwright browser matrix passed: Chromium, Firefox and WebKit at desktop/tablet/mobile; 114 checks passed, 0 failed, 3 WebKit keyboard warnings; axe-core found no final WCAG A/AA violations after the contrast fix.
- [x] Browser PWA checks passed: manifest found, service worker registered at `/`, responsive overflow absent, and scorer/viewer access restrictions verified.
- [x] Clean full organizer browser rehearsal passed with no problems: setup, registration/approval, auction preparation, toss, scoring, suspend/resume, correction review/approval, innings transition, Official result, viewer scorecard, standings and privacy.
- [x] Bounded failure-injection drill passed: stopping Postgres made the DB-backed viewer request unavailable; restarting Postgres restored health and the same viewer request returned HTTP 200 with intact LIVE data.
- [x] App-crash recovery drill passed: killing the app container made the viewer unavailable; restarting the app restored health and the same LIVE scorecard returned HTTP 200 with intact score data.
- [x] Combined restart drill passed: stopping both app and PostgreSQL, then starting the full Compose stack, restored both services healthy and preserved the LIVE scorecard (`HTTP 200`, 1 run, 1 legal ball).
- [x] Organizer accessibility follow-up passed: setup, teams, applicants, auction, fixtures and standings at desktop/mobile; 12 checks, zero axe violations and no horizontal overflow.
- [x] Investigated the three WebKit keyboard warnings: scorer anchors are visible and `tabIndex: 0` with valid hrefs; the warning is specific to Playwright WebKit synthetic Tab behavior on this Windows runner and remains a manual Safari/iOS gate.
- [x] Backup/restore drill re-run on Windows Docker: dump created, temporary marker removed, restore completed, `RESTORED_VALUE=backup-ok`, and the app returned to healthy.
- [x] Production-config sanity checks passed locally: unauthenticated `/api/v1/auth/me` returned 401, Swagger UI returned 404 with Swagger disabled, security headers were present, and the XSRF-TOKEN cookie was issued.

## Blocked

- [x] `docker ps`, `docker compose ps`, health, logs, stats and database checks — completed after elevated Docker-pipe access was granted.
- [x] Browser-based testing and screenshots — active scorer/live-scoring/viewer matrix completed across three engines and three viewports; organizer first-use, physical devices and screen-reader checks remain pending.
- [ ] Fresh frontend test/lint run from the host — blocked because no active Node.js version is configured; the prior Docker/Maven verification included the frontend build and earlier Vitest/ESLint checks.
- [x] Connected 48-player auction and complete tournament simulation — Module 7 rehearsal verified through application APIs.

## Pending

- [x] Execute `./mvnw verify` — passed from elevated context; the non-elevated sandbox attempt still fails at `npm ci` with npm `Exit handler never called`.
- [x] Execute frontend typecheck and production build via Docker/Maven; frontend unit/lint suite remains separate pending coverage.
- [x] Rebuild/restart the existing Docker app image and browser-verify `BUG-VIEW-001` after owner approval.
- [x] Inspect security response behavior and headers; dedicated CSRF/idempotency/optimistic-lock acceptance coverage exists in the automated suite, but a full manual endpoint matrix remains pending.
- [ ] Build requirement traceability matrix from 149 ACs.
- [ ] Complete screen-by-screen and API inventory.
- [x] Populate defect, UX, performance, architecture and Docker reports with executable evidence; remaining gaps are called out rather than marked passed.

## Current execution notes

- The non-elevated Maven verification attempt stopped at frontend `npm ci` with `npm error Exit handler never called`; the elevated Docker/Maven verification passed.
- Elevated full verification later passed: 372 Java tests, 0 failures/errors/skips. The integration suite logged several `AsyncRequestNotUsableException`/`HttpMessageNotWritableException` messages when SSE clients disconnected during teardown; those tests still passed and this is retained as a reliability follow-up, not a verified functional failure.
- The dedicated 800-player load test uses embedded PostgreSQL and completed within its 60-second timeout.
- Host NVM remains unusable, but the Maven-managed Node runtime and installed Python 3.14 + Playwright were used for the Docker build and Module 7 rehearsal.

## Evidence policy

No blocked or unexecuted check is reported as passed. Runtime metrics, screenshots, browser-console results and database-consistency claims require actual execution evidence.

