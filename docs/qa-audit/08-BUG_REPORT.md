# Bug Report

## Confirmed defects

| ID | Module | Severity | Reproduction | Expected | Actual | Evidence / recommendation |
|---|---|---|---|---|---|---|
| BUG-VIEW-001 | Public viewer auction / big screen | P2 | Create a clean tournament, open `/v/{code}/auction` or `/v/{code}/big-screen` before starting an auction | Show a clear empty-state such as “Auction has not started” | Page remained on `Loading…`; `/api/v1/viewer/{code}/auction?afterSeq=0` returns HTTP 404 | Fixed in `web/src/features/auction/shared.ts`, `ViewerAuctionPage.tsx`, and `BigScreenPage.tsx` by mapping only the typed `AUCTION_NOT_FOUND` 404 to a standby view; backend contract unchanged. Regression `BUG_VIEW_001_preAuction404BecomesStandbyView` added. Verified after Docker rebuild/restart in the browser on both routes at `http://localhost:8080/v/ENGA69CP`; rendered “Auction has not started” and browser error/warning log was empty. |

## Confirmed audit blockers

| ID | Classification | Severity | Evidence |
|---|---|---|---|
| ENV-001 | Environment blocker | P1 for audit execution, resolved | Docker engine operations initially failed with permission denied; elevated access restored the deployment |
| ENV-002 | Environment/tooling blocker | P2 for audit execution | Full Maven verify fails in frontend `npm ci` with npm `Exit handler never called`; Java tests did not execute in that run |

No product defect is confirmed from a blocked runtime. Static risks are recorded as follow-up items, not defects, until behavior is reproduced.

## Resolution history

- **Status:** Fixed and verified.
- **Build evidence:** Docker image build completed with `npm ci`, TypeScript compilation, Vite production build, Java compilation and packaged Spring Boot JAR.
- **Runtime evidence:** `app` and `db` containers healthy; Flyway schema 012 up to date; API continues to return the intentional typed 404; browser shows the explicit standby state on Auction and Big Screen with no console errors or warnings.

## Verification follow-up

- Full elevated `./mvnw.cmd verify` passed with 372 tests, 0 failures, 0 errors and 0 skipped.
- The test log contains SSE disconnect noise (`AsyncRequestNotUsableException` followed by a `ProblemDetail` converter warning) during client teardown. The related tests passed; investigate separately before production approval if the noise is reproducible with active clients rather than teardown-only disconnects.

