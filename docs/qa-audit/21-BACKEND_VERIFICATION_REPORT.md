# Backend verification

Run date: 2026-12-26. Java integration tests used the application's real HTTP endpoints and fresh embedded PostgreSQL on loopback. Flyway applied migrations V001 through V020 to the empty test database.

## Verification and artifacts

| Run | Result | Evidence |
|---|---|---|
| Initial `mvnw.cmd verify` | Stopped in `npm ci` with a peer dependency conflict between `jest-dom` 8 and Vitest 4. Java tests did not start. | Frontend integration details in the current QA report |
| Backend baseline `mvnw.cmd -Dskip.web=true verify` | 470 tests, 2 failures, 0 errors, 0 skipped. The admin test expected the Spring Security authority suffix in the API response. The new scoring regression reproduced a changed ball being treated as a successful retry. | [Baseline log](../../app/target/readiness-backend-baseline.log) |
| Focused scoring and authentication regressions | 24 tests passed. This includes retry after suspension, invalid toss selections, parallel scorer starts, and the organizer scoring a different fixture while the scorer holds one. | [Focused log](../../app/target/readiness-backend-regressions.log) |

The inherited coverage report listed 7,477 of 7,772 lines and 3,639 of 4,167 branches, or 96.20% and 87.33%. It was generated before this run and cannot establish an independent baseline. Regenerating the baseline from execution data produced scoring-class version mismatches, so that report is unsuitable for a before/after comparison.

The Maven `verify` phase checks both 95% thresholds at bundle level. The coverage agent writes a fresh execution file for each test fork and instruments application classes under `com.bolibazz`. JaCoCo still analyzes the entire application module without report or check exclusions. The agent package scope avoids trying to instrument Java 25 runtime and framework classes with the repository's JaCoCo version. [JaCoCo configuration](../../app/pom.xml)

## Defects and regressions

| Severity | Defect | Resolution and evidence |
|---|---|---|
| P1 | Scorers could claim an organizer-started fixture while holding a live fixture. Separate match locks also let two starts pass the same precondition concurrently. | The toss, device takeover and first score paths use the same transaction-scoped claim guard. It serializes new claims by tournament and includes a match with innings two suspended. The tests exercise a blocked claim and two simultaneous starts. [Scorer acceptance tests](../../app/src/test/java/com/bolibazz/scoring/ScorerAccessAndLiveIT.java) |
| P2 | The ball idempotency comparison omitted player assignments and permission fields. A retry also failed after a match stopped accepting new balls. | An exact retry returns the existing match without writing another delivery. The service compares the resource ID and full request and still recognizes entries recorded by the earlier format. The regression covers changed input, suspension and delivery count. [Ball retry acceptance test](../../app/src/test/java/com/bolibazz/scoring/LiveScoringIT.java) |
| P2 | The toss endpoint could accept a non-participating team from the same tournament or an arbitrary decision. | The service requires a fixture team and a `BAT` or `BOWL` decision before changing state. The integration test checks both errors, unchanged fixture status and a valid bowling decision. [Toss acceptance test](../../app/src/test/java/com/bolibazz/scoring/LiveScoringIT.java) |
| P3 | The admin unit test expected `ADMIN` in `/auth/me`, whose API role is `PLATFORM_ADMIN`. | Corrected the assertion to check the exact API role. [Authentication controller test](../../app/src/test/java/com/bolibazz/identity/AuthAndScoringControllerUnitTest.java) |

## Defensive checks and remaining gaps

- Existing HTTP tests cover organizer and scorer tournament isolation, viewer allow-lists, role boundaries, CSRF, rate limits, credential revocation, and security headers. These checks exercise documented permissions against synthetic local data. A transitive dependency vulnerability scan and production session or reverse-proxy configuration validation are outside this backend evidence.
- `AC-LDR-04` is partly covered by the leaderboard snapshot test. The correction service can adjust outcome, runs and dismissal. It currently retains the original striker and non-striker IDs, so the documented 2D attribution example remains unverified.
- `AC-QUA-03` checks the worked example's statuses and some wins-needed outcomes. The exact conditional copy is a gap. `AC-QUA-07` is proposed and the existing assertion checks presence and reference score without validating both margins. Static review found that the margin code selects the highest qualifying NRR near the cutoff, including the league leader, and substitutes fallback numbers when the reference-score calculation cannot reach it.
- Backend automated results and API-level scenarios do not establish browser role coverage, backup restoration, production capacity or full OWASP verification. These results should be read with the browser and operational evidence in this directory.
