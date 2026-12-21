# QA and audit evidence

This directory contains the test plan, requirement traceability, security review, performance evidence, browser findings and production-readiness decisions.

## Start here

- [Executive summary](00-EXECUTIVE_SUMMARY.md) — current release verdict.
- [Audit progress](audit-progress.md) — live checklist of completed and pending work.
- [Browser and accessibility report](20-BROWSER-ACCESSIBILITY_REPORT.md) — Playwright, axe-core, responsive and UX evidence.
- [Production readiness report](19-PRODUCTION_READINESS_REPORT.md) — release gates and operational limitations.

## By topic

| Topic | Evidence |
|---|---|
| Requirements and coverage | [Traceability matrix](02-REQUIREMENT_TRACEABILITY_MATRIX.md), [test cases](03-TEST_CASES.md) |
| Functional testing | [E2E report](04-E2E_TEST_REPORT.md), [auction report](05-AUCTION_TEST_REPORT.md), [scoring report](06-SCORING_TEST_REPORT.md) |
| Security and architecture | [Security review](12-SECURITY_REVIEW.md), [architecture review](14-ARCHITECTURE_REVIEW.md) |
| Operations | [Docker environment](15-DOCKER_ENVIRONMENT_REPORT.md), [deployment review](16-DOCKER_DEPLOYMENT_REVIEW.md), [performance report](13-PERFORMANCE_REPORT.md) |
| UX and accessibility | [UI/UX review](09-UI_UX_REVIEW.md), [screen ratings](11-SCREEN_WISE_RATINGS.md), [browser report](20-BROWSER-ACCESSIBILITY_REPORT.md) |
| Issues and roadmap | [Bug report](08-BUG_REPORT.md), [improvement roadmap](18-IMPROVEMENT_ROADMAP.md) |

## Evidence rules

- A checked item must have a command, browser run or recorded operational result behind it.
- Manual-only gates are labeled as pending; they are never inferred from automation.
- Generated screenshots, logs, credentials, database dumps and local rehearsal output stay under ignored paths.
