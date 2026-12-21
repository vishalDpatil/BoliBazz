# Production Readiness Report

## Provisional verdict

**NOT READY FOR PRODUCTION** — local functional and bounded operational evidence is strong, but release evidence is still incomplete. This is not a claim that the application is functionally broken; it is a release gate based on unverified production configuration and remaining operational/device coverage.

## Current gates

- Backend focused rules: passed 68/68 in the targeted run.
- Full Maven security/ownership/viewer/scorer integration: 372 tests passed; SSE client teardown logs remain a reliability follow-up.
- Full `./mvnw verify`: passed with 372 tests and a successful frontend production build.
- Docker deployment: blocked by engine permission.
- Complete local tournament simulation: passed, including 48-player auction, 16 official fixtures, viewer privacy checks and final result publication.
- Active scorer API rehearsal: passed on an isolated local tournament, including first-login password setup, toss/live transition, suspend/resume, valid ball entry and correction proposal.
- Browser E2E: Playwright matrix passed 114 checks with 0 failures across Chromium, Firefox and WebKit at desktop/tablet/mobile; three WebKit keyboard traversal warnings remain for manual Safari/device verification.
- Full isolated organizer browser rehearsal: passed with no problems, including Official result and public viewer scorecard/standings/privacy verification.
- Bounded performance and app restart recovery: verified locally; backup/restore was re-run on Windows Docker with `RESTORED_VALUE=backup-ok` and the app returned healthy.
- Bounded failure injection: passed a local Postgres outage/recovery drill; a DB-backed viewer request became unavailable while Postgres was stopped and recovered with HTTP 200 after restart.
- App-crash recovery: passed locally; the app container was killed, the viewer became unavailable, and the same LIVE scorecard recovered with HTTP 200 after the app restarted healthy.
- Combined restart: passed locally; stopping both app and PostgreSQL and starting the full Compose stack restored both services healthy and preserved the LIVE scorecard (`HTTP 200`, 1 run, 1 legal ball).
- Organizer accessibility follow-up: 12 desktop/mobile route checks passed with zero axe violations and no horizontal overflow.
- Local production-config sanity: passed for unauthenticated 401 behavior, disabled Swagger exposure (404), security headers and XSRF cookie issuance. Production secrets, HTTPS/cookie-hardening, off-site backup copies and monitoring still require deployment-environment validation.
- Physical accessibility/device matrix, screen-reader testing and off-site backup verification remain unverified; broader failure-injection coverage beyond the bounded database drill is also pending.

## Review status

This report has been reviewed against the latest local evidence. It remains **NOT READY FOR PRODUCTION**; owner approval and the remaining release gates are still required.

