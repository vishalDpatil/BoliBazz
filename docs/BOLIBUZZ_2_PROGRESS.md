# BoliBuzz 2.0 progress

Working on feature/bolibuzz-2.0. Preserve the ten supplied reference sheets and the existing Docker volumes.

## Phase 0
- Reused the feature branch. Inventory at HEAD includes 279 Java, 79 TSX, 26 TS, 21 SQL and 17 Python files. Modules 1–6 exist. Docker app and database reported healthy on 8080 and 5432.
- Reviewed the ten reference sheets together. Captured initial Chromium views at 360, 768 and 1440. The first capture was blank during the authentication redirect, so repeat after the form renders.
- Priorities in order are captain integrity, fielding and scoring, live read efficiency, viewer navigation, browser and tournament checks, coverage and review.

## Implementation
- Owner retained existing scoring exceptions and permitted owners to captain at existing cost, squad and role limits.
- Replaced per-player round-two lookups with a scoped join and anti-join. Reused ordered teams and aggregated role counts once. Removed cross-key React Query placeholders.
- In progress: draw, fielding, visual system, verification. See TEST_REPORT.md for measurements as available.

## Integration and verification
- Implemented persisted draws, withdrawal accounting, scoring and fielding credits, official leaderboards, viewer navigation and QR. Updated requirements, OpenAPI, generated types and regression tests.
- Ran free and paid rehearsals, verified persistence after application restarts and rebuilt the local preview on port 18082. Repeated baseline captures after the authentication redirect.
- Fixed official result presentation, contrast, accessible labels, fullscreen overlap and the 360 px organizer header. Retested six organizer routes and eight viewer routes.
- 486 Java and 167 web tests passed. Line coverage reached 95.31% and 95.86%. Branch gates remain below 95%. See [release review](FINAL_REVIEW.md) for the outstanding checklist, scope and evidence.

## Owner participation
- Added owner QR invitations for team and captain stages. Each grant is tournament scoped, valid for the current draw version and consumed in the transaction that advances the draw. The organizer authorizes the grant and still confirms each allocation.
- Added migration V024, OpenAPI endpoints, owner phone page and tests. The focused Maven run passed four tests and the focused frontend run passed three tests. Full visual parity and global coverage gates remain open.

## Screen verification
- Added dedicated viewer routes for commentary, squad details, player profiles and tournament leaders. Registration now shows a payment-pending receipt for paid tournaments.
- Added a team and captain reveal display within the existing staged draw. Added opt-in Chromium captures to the isolated tournament rehearsal and a separate runner for completed screens.
- Captures use synthetic data and two viewport sizes where possible. The screen matrix records the difference between an observed state and full reference fidelity.

## Remaining feature completion
- Implemented returning private payment-status lookup (`V025`, `X-Status-Token`, `/r/:token/status`), personal player statistics on public player profiles, public live draw reveal (`GET /api/v1/viewer/{code}/captain-draw` on `/v/:code/big-screen`), and client-side PNG poster export (`drawPoster.ts`).
- Regenerated `web/openapi.json` and TypeScript API types. Updated `UI_SCREEN_MATRIX.md` (rows 03, 04, 37) and `TEST_REPORT.md`.
- Verified with `.\mvnw.cmd -f app\pom.xml verify` (488/488 Java tests passed; JaCoCo 95.21% lines, 85.54% branches) and Vitest (179/179 tests passed; 95.42% lines, 93.56% statements, 90.94% functions, 84.25% branches). Coverage thresholds were left unchanged at 95%; branch/statement/function gates remain open.

## Visual polish and final local verification
- Inspected representative Chromium captures across viewer, organizer, auction, draw, and scoring screens. Fixed fullscreen reveal bottom clipping (`web/src/features/auction/chitthi.css`) and awards leader card `<dd>` margin alignment, ≤420 px stacking, and stat value display (`web/src/shared/theme.css`, `web/src/features/viewer/PublicAwardsPage.tsx`, `PublicAwardsPage.test.tsx`).
- `npm --prefix web run lint`, `typecheck`, `build` clean. Vitest coverage (36/36 files, 179/179 tests; 95.51% lines, 93.61% statements, 91.10% functions, 84.27% branches), and Maven verify (488/488 tests, 0 failures/errors/skips, JAR repackaged; JaCoCo 95.21% lines, 85.54% branches).
- Updated `FINAL_REVIEW.md`, `TEST_REPORT.md`, and `UI_SCREEN_MATRIX.md`. All work remains local on `feature/bolibuzz-2.0`; no push or deployment.

## Coverage push, defect fix, and sandbox constraints
- Expanded frontend tests across `ChitthiDraw.test.tsx`, `PublicSquadDetailPage.test.tsx`, `BigScreenReveal.test.tsx`, `auctionControl.test.tsx`, `applicants.test.tsx`, and `scoring.test.tsx`.
- Fixed a real UX defect uncovered while testing `ApplicantsPage.tsx`: `copyJerseyCsv()` failure now sets `copyError` and renders inside the `role="alert"` error box instead of showing a green `✓` tick (`bulkNotice`).
- Re-verified frontend tests with untouched 95% thresholds: **36/36 files, 187/187 tests passed** — **95.14% statements** (3727/3917, now passing 95%), **96.97% lines** (3201/3301, passing 95%), **93.01% functions** (1171/1259), **86.12% branches** (4245/4929).
- Audited `ViewerController.java`, `ViewerService.java`, and `CaptainDraw.java` to confirm private player accounts, phone/contact details, fees, refunds, pending applications, and unrevealed draw picks remain outside public viewer scope (`X-Status-Token` remains private on `/api/v1/register/{token}/status`).
- Blocked in sandbox: `.\mvnw.cmd` cannot read `C:\Users\Vishal\.m2\settings.xml` (Access is denied), so Java branch coverage remains at the prior measured **85.54% (3899/4558, 659 missed)** and `./mvnw verify` could not be re-run here. Docker named pipe (`npipe:////./pipe/docker_engine`) is also denied in sandbox, so live recaptures for screens `03`, `04`, `36`, `37` and new 1440 px captures for `03`, `21`, `28` remain pending outside the sandbox.
- Operational gaps (production-like DB backup/restore drill, sustained 200-viewer load test, physical camera QR handoff, human usability trials) remain open and clearly recorded. Existing backup/restore scripts (`scripts/backup-db.ps1`, `scripts/restore-db.ps1`) were inspected and ready for execution in an isolated Docker environment.

