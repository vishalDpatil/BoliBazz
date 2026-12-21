# BoliBazz Project Plan

Last reviewed: 2026-12-17

This document is the quick-start map for the product and codebase. The detailed product rules remain in `requirements/` and `decision-log.md`; the module designs and exact source snapshot remain in `architecture/` and `rebuild/`.

## Product foundation

BoliBazz is a mobile-first progressive web app for running local box-cricket tournaments. It supports one organizer per tournament, a tournament-scoped scorer, public player/helper registration and a read-only public viewer. The key workflow is:

1. Create a tournament, teams, match rules and access links.
2. Collect player applications and cash fees; verify payment and approve players into a feasible pool.
3. Run the auction, record bids and sales, manage team purses and squads.
4. Generate fixtures, schedule matches and lock eligible lineups.
5. Record toss and ball-by-ball scoring; resolve corrections and approve official results.
6. Publish live scorecards, standings, NRR, qualification outlook, leaderboards and public exports.

The requirements package describes a complete MVP, including big-screen auction mode, replacement players, walkovers, Super Overs, score corrections, audit history, and private/public data boundaries. DLS, online payments, multi-language support, group stages and offline-first scoring are deferred.

## Repository layout

| Path | Responsibility |
|---|---|
| `app/` | Java 21 and Spring Boot modular monolith; REST API, security, PostgreSQL access, Flyway migrations, backend tests, and packaged web assets. |
| `app/src/main/java/com/bolibazz/` | `identity`, `tournament`, `registration`, `auction`, `fixtures`, `scoring`, `standings`, `viewer`, `export`, and `shared` feature modules. |
| `web/` | React + TypeScript PWA, organized by feature; API client/types, shared components, styles, and OpenAPI snapshot. |
| `api-tests/` | Bruno API collection for authenticated and public API journeys. |
| `e2e/` | Browser journeys and HTTP smoke scripts. |
| `scripts/` | Database backup and restore scripts. |
| `docs/requirements/` | Product requirements, business rules, workflows, edge cases, acceptance criteria. |
| `docs/architecture/` | Technical architecture, module designs, staging and production readiness. |
| `docs/rebuild/` | Exact source export, database/API/code maps, and restoration guide. |
| `docs/planning/development-tracker.md` | Milestone history and owner acceptance status. |
| `docs/decision-log.md` | Confirmed business decisions and change history. |

The app is a modular monolith: feature packages have clear boundaries, run in one deployable, and use plain Java rule engines for complex auction, fixture and scoring calculations. React is built into the Spring Boot JAR. PostgreSQL and append-only Flyway migrations hold the system of record.

## Quality and safety foundations

- Every tournament-owned query is scoped by tournament ID; access to another owner's records returns 404.
- Viewer API models use explicit public allow-lists and must never expose contact, payment, refund, pending-application or top-up cash data.
- Bids, sales, payments, top-ups and deliveries use idempotency and transaction-level consistency. Version checks protect concurrent edits.
- Deliveries and financial events are facts; scorecards, standings and player statistics are derived from those facts so corrections can be recalculated.
- Important writes are audited. Business-rule changes must update the decision log, requirements, acceptance criteria and affected tests together.
- Migrations are append-only. Public deployment requires separate owner approval.

## Delivery sequence

The implementation is organized as eight modules, with product work completed before production operations:

| Module | Outcome | Current documented state |
|---|---|---|
| 1. Ownership and setup | Admin/organizer access, tournament rules, teams, templates and access links | Accepted |
| 2. Registration and payments | Public applications, cash verification, approvals and refunds | Demo ready; owner acceptance pending |
| 3. Auction and squads | Feasibility-checked bidding, sales, purse ledger, top-ups and squad views | Demo ready; owner acceptance pending |
| 4. Fixtures and lineups | Schedule generation, lineups, walkovers and short-handed checks | Demo ready; owner acceptance pending |
| 5. Scoring and corrections | Live innings, Super Overs, corrections, Official results and ranking calculations | Demo ready; owner acceptance pending |
| 6. Viewer and standings | Public portal, live updates, standings, outlook, leaderboards and exports | Demo ready; owner acceptance pending |
| 7. Staging rehearsal | Docker rehearsal, realistic tournament journey, backup and restore drill | Local rehearsal complete; public staging approval pending |
| 8. Production readiness | Security, operations, recovery and go-live checklist | Readiness documents drafted; deployment needs separate approval |

Use `docs/planning/development-tracker.md` for detailed module checklists and the recorded test/demo history. The exact source export in `docs/rebuild/` was generated later than some planning documents; where milestone counts or implementation details differ, treat that export as the code snapshot and the tracker as milestone history. Confirm status against the actual checkout before making release decisions.

## Next implementation and review work

The rebuild snapshot calls out these known functional gaps for follow-up, even though their current tests may pass:

1. Abandoned playoff matches must advance the higher league seed; knockout-only advancement needs a recorded random draw winner.
2. Corrections to Official results need bracket protection and reseeding rules, including the re-approval flow.
3. Unfilled playoff fixtures need a clear explanation of which Official results are still pending.
4. Replacements must not overwrite a lineup that is already locked.
5. Pairs-only running rules must be applied when deliveries are saved.

These are listed in detail in `docs/rebuild/00-REBUILD-GUIDE.md` §11. Resolve them in their relevant modules and update the acceptance-criterion tests to assert full behavior. Then reconcile status/counts in the development tracker against the restored source and current verification results.

## Local start

Install JDK 21 and start the local app from the repository root:

```powershell
.\mvnw.cmd -pl app spring-boot:test-run
```

Open `http://localhost:8080`. See `README.md` for API, Docker, frontend, and test commands. First-run dependency downloads require network access. This project restoration was created from the documentation source export; the build has not been run as part of this setup task.

