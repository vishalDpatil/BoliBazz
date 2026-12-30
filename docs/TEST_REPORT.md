# Verification checkpoint

| Check | Evidence | Outcome |
|---|---|---|
| Spring, PostgreSQL, Flyway | tmp/stable.log | 486 tests passed, zero failures, errors or skips. All 23 migrations applied. |
| JaCoCo | app/target/site/jacoco/jacoco.csv | 95.31% lines and 85.98% branches. Verify exits unsuccessfully on branch coverage. |
| Vitest | tmp/web6.log | 167 passed in 30 files. Lines 95.86%, statements 94.01%, branches 85.13%, functions 91.24%. Only lines clear 95%. |
| Web build | tmp/ui7.log, tmp/lint6.log, tmp/type6.log | Production bundle built. No lint or type diagnostics. The last CSS wrap change was tested by rebuilding and recapturing. |
| Packaging | tmp/package7.log | Spring Boot JAR built using the separately built web assets. |
| Paid rehearsal | tmp/paid.log, tmp/paid-check.log | 48 registrations with simulated INR 100 fees verified, approvals, six persisted unique owner/team/captain assignments, 36 first-round purchases, six automatic sales, six squads of eight with valid roles and nonnegative purses. 15 league matches and final confirmed in 25.19 seconds including setup. Mumbai Mavericks won. Rechecked after app restart. |
| Browser | tmp/visual4.log, tmp/org7.log | Eight viewer routes at 360, 768 and 1440 px. No serious or critical axe findings on the 360 px sample after fixing brand labeling and innings tab contrast. Six organizer routes at 360 and 1440 px. Dashboard body width reduced from 417 to 360 at 360 px. |
| Standings | tmp/visual2.log, tmp/visual4.log, tmp/org7.log | 100 requests, 20 workers. Localhost median/p95 2095/2724 ms before and 2087/2491 ms after snapshot reuse. Direct IPv4 on final build 127/554 ms. Connection setup and build contention vary. No production capacity inference. |

The first baseline run passed 479 tests but overlapping compilation invalidated coverage. The full Maven retry passed 486 tests but three classes changed during measurement. The stable run used separate web compilation and mvnw.cmd "-Dskip.web=true" verify. Frontend tests used a separate workspace copy to avoid concurrent npm ci deleting installed tools. Thresholds are unchanged.

The rehearsal uses browser login and HTTP workflows. It does not demonstrate every UI step. Payment verification was simulated. The script verifies squad counts, winner, standings and a public field exclusion sample. It does not test a database backup restore, a sustained 200-viewer workload, all dismissal variants, scorer handoff or full awards. Restart verification reuses the same database.

## Owner invitation verification

The focused clean build passed all four API contract and draw integration tests. The updated Vitest run passed 170 tests in 31 files. It measured 95.56% lines, 93.82% statements, 84.96% branches and 91.45% functions. The frontend coverage gate still fails. Logs are in tmp/invite-clean.log and tmp/owner-coverage-final.log.

The full Maven run passed all 487 tests. JaCoCo measured 95.38% lines and 85.78% branches. The Maven verification gate still fails on branch coverage. See tmp/owner-verify.log.

The isolated Docker rehearsal exercised five single-use owner links through Chromium at 360 px. The sixth allocation followed the automatic final-trio rule. The tournament completed with 48 paid registrations, six captains, 36 first-round sales, six automatic sales and 16 official matches. The elapsed time included a 61-second registration rate-limit wait. Evidence is in tmp/owner-rehearsal.log and tmp/screens2/21-360.png.

## Screen verification update

Chromium captures now cover all 39 rows in the [screen matrix](UI_SCREEN_MATRIX.md). The latest capture runs logged 81 viewport measurements at 360 or 1440 px, with the document width matching the viewport in each measurement. The isolated rehearsal completed six captains, six automatic auction sales, 48 squad places and 16 official matches. A separate six-team knockout tournament verified the bracket view. Registration receipt, owner participation and the sold banner have mobile captures. Commentary was recaptured from the official result after the earlier capture showed a loading state.

Build, type-check and lint passed. All 171 frontend tests passed. Coverage was 95.10% lines, 84.56% branches, 93.41% statements and 90.90% functions. All 487 Maven tests passed, with 95.38% lines and 85.78% branches. The coverage gates remain below their configured thresholds. The isolated preview was refreshed from a successful package with the visually reviewed frontend assets.

Figures come from tmp/screens-tests.log, tmp/screens-verify.log, tmp/screens-final5.log, tmp/screens-completed6.log and tmp/commentary-visual.log. Public artwork fidelity, persistent private payment lookup and personal player statistics remain open.

A second rehearsal against the refreshed Docker preview verified that the open commentary page displayed the first ball without a reload, then completed all 16 official matches. The current screen 08 captures show this live state. See tmp/live-commentary.log.

## Feature completion verification

- Implemented returning private payment-status lookup (`V025__applicant_status_token.sql`, `GET /api/v1/register/{token}/status` with `X-Status-Token`, `RegistrationStatusPage.tsx`, and private bookmarkable link in `RegistrationFormPage.tsx`).
- Implemented personal player statistics (batting, bowling, fielding, MVP, and match breakdown) on `PublicSquadDetailPage.tsx` from official leaderboards.
- Implemented public live draw reveal (`GET /api/v1/viewer/{code}/captain-draw` rendered on `/v/:code/big-screen` before auction starts) exposing only revealed picks and remaining pool counts.
- Implemented client-side PNG poster export (`drawPoster.ts`) on both `BigScreenPage.tsx` and `ChitthiDraw.tsx`.
- Regenerated `web/openapi.json` via `ApiContractIT -Dbolibazz.updateApi=true` and rebuilt TypeScript API types and production bundle.
- Added automated tests: `AC_REG_08_privatePaymentStatusTracksSubmissionWithoutLeakingOtherPlayers`, public live reveal assertions in `CaptainDrawIT`, extra validation coverage in `CaptainDrawTest`, `RegistrationStatusPage.test.tsx`, `drawPoster.test.ts`, `BigScreenReveal.test.tsx`, `PublicAwardsPage.test.tsx`, and expanded `PublicSquadDetailPage.test.tsx`.
- `.\mvnw.cmd -f app\pom.xml verify`: `npm ci`, OpenAPI type generation, production web build, JAR packaging, and **488/488 Maven tests passed** (0 failures, 0 errors, 0 skips; all 25 Flyway migrations applied). JaCoCo measured **95.21% lines (7872/8268)** and **85.54% branches (3899/4558)**; `verify` still exits non-zero on the untouched 95% branch threshold.
- Vitest (`vitest run --coverage --root web`): **36/36 test files, 179/179 tests passed**. Coverage measured **95.42% lines**, **93.56% statements**, **90.94% functions**, and **84.25% branches**; the untouched 95% thresholds remain unmet for statements, functions, and branches.

## Visual polish & re-verification

- Visually reviewed representative Chromium captures across viewer, organizer, auction, draw, and scoring flows. Fixed two layout bugs spotted in the captures:
  - Fullscreen chitthi reveal (`web/src/features/auction/chitthi.css`): tightened `.chitthi:fullscreen` typography and spacing so the bottom caption no longer clips at 1440×900 (`37-1440.png`).
  - Champion & awards leaders (`web/src/shared/theme.css`, `web/src/features/viewer/PublicAwardsPage.tsx`): reset default `<dd>` margin inside `.stat-card`, stacked `.awards-stat-grid` cleanly on ≤420 px screens, and displayed each leader's key stat (`runs`, `wkts`, `pts`, `dismissals`). Updated `PublicAwardsPage.test.tsx`.
- `npm --prefix web run lint`: exited 0 (no diagnostics).
- `npm --prefix web run typecheck`: exited 0 (regenerated `web/src/generated/api-types.ts`, `tsc -b` clean).
- `npm --prefix web run build`: exited 0 (`171 modules`, `vite build` 1.78s, entry JS `334.70 kB`, gzip `104.68 kB`).
- Vitest (`npx --prefix web vitest run --root web --coverage`): **36/36 test files, 179/179 tests passed**. Coverage: **95.51% lines**, **93.61% statements**, **91.10% functions**, **84.27% branches**. Exits non-zero on the untouched 95% statement/function/branch thresholds.
- Maven (`.\mvnw.cmd -f app\pom.xml "-Dskip.web=true" verify`, using the freshly built web assets): **488/488 tests passed** (0 failures, 0 errors, 0 skips; 402 classes analyzed, JAR repackaged). JaCoCo exits non-zero on the untouched 95% branch threshold (**85.54% branches**).
- Remaining unverified items: fresh post-fix Chromium captures for screens `03`, `04`, `36`, `37` and 1440 px captures for `03`, `21`, `28`; production-like DB backup/restore drill; sustained 200-viewer load test; physical camera QR handoff; human usability trials.

## Latest coverage push & sandbox verification

- Added targeted frontend tests in:
  - `web/src/features/auction/ChitthiDraw.test.tsx` (reload draw, mode toggle, digital draw, owner invitation error & focus, fullscreen toggle, missing ID fallbacks, poster download).
  - `web/src/features/viewer/PublicSquadDetailPage.test.tsx` (query error, unavailable squad/player, missing share card, name-based stat fallback, leaderboards error).
  - `web/src/features/auction/BigScreenReveal.test.tsx` (fullscreen button, `F` shortcut, wakeLock release, standby draw, complete draw with photos, live lot with bids).
  - `web/src/features/auction/auctionControl.test.tsx` (captain assignment, search filter, reset cancel, 409 stale state sync, initial load error).
  - `web/src/features/applicants/applicants.test.tsx` (role filter, empty view, non-standard jersey size, CSV copy failure alert).
  - `web/src/features/scoring/scoring.test.tsx` (1-tap runs, retired hurt non-striker, custom runs, tied Super Over outcome).
- Fixed real defect in `web/src/features/applicants/ApplicantsPage.tsx`: `copyJerseyCsv()` clipboard failure now displays via `copyError` inside the `role="alert"` error box instead of `bulkNotice` (which showed a green `✓` checkmark).
- Vitest (`npx --prefix web vitest run --root web --coverage --coverage.reporter=text-summary`): **36/36 test files, 187/187 tests passed** (0 failures). Coverage with untouched 95% thresholds:
  - **Statements**: **95.14%** (`3727/3917`) — **meets 95% gate** (up from 93.61%).
  - **Lines**: **96.97%** (`3201/3301`) — **meets 95% gate** (up from 95.51%).
  - **Functions**: **93.01%** (`1171/1259`) — **below 95% gate** (up from 91.10%; 26 more functions needed).
  - **Branches**: **86.12%** (`4245/4929`) — **below 95% gate** (up from 84.27%; 438 more branches needed).
- Maven (`.\mvnw.cmd -f app\pom.xml -Dskip.web=true test-compile -o`): **blocked in sandbox** with `Non-readable settings C:\Users\Vishal\.m2\settings.xml (Access is denied)`. Last verified Maven run remains 488/488 tests passed, JaCoCo **95.21% lines (7872/8268)**, **85.54% branches (3899/4558, 659 missed across 79 classes)**.
- Visual recaptures (`03`, `04`, `36`, `37` and 1440 px for `03`, `21`, `28`): **blocked in sandbox** because Docker named pipe (`npipe:////./pipe/docker_engine`) is denied and the local preview (`http://localhost:18082`) cannot be reached from the sandbox. Visual inspection of the existing captures `tmp/screens6/36-360.png` and `tmp/screens5/37-1440.png` confirmed both pre-fix defects (`<dd>` indent / cramped 2-column grid on awards; bottom caption clipping on fullscreen reveal) that are fixed in CSS (`theme.css`, `chitthi.css`).
- Privacy check: verified `ViewerController.java`, `ViewerService.java`, and `CaptainDraw.java` enforce explicit public allow-lists; private player accounts, contact info, fees, refunds, pending applications, and unrevealed draw picks are never exposed publicly.
- Operational verification still open (not run): production-like DB backup/restore drill (`scripts/backup-db.ps1` / `scripts/restore-db.ps1` inspected locally), sustained 200-viewer load test, physical camera QR handoff, human usability trials.

