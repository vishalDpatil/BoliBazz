# BoliBazz – Development Plan

Version: 0.1 for owner approval
Date: 2026-12-13
Status: **Plan only. Coding starts after you approve the module 1 design (document 04) and this plan.**
Follows the delivery sequence in the project brief §12: requirements → architecture → build module by module → staging rehearsal → production (separate approval).

---

## 1. How each module is built

Every module follows the same seven steps. Nothing moves to the next step without the previous one passing.

| Step | What happens | Your involvement |
|------|-------------|------------------|
| 1. Design | Low-level design: tables, API, rules, screens, tests (like document 04) | **Approve** |
| 2. Rules engine first | Business rules as plain Java with unit tests built from the acceptance criteria (e.g. feasibility, scoring) | – |
| 3. Database and API | Flyway migration, services, REST endpoints, API tests against real PostgreSQL | – |
| 4. Screens | React screens on top of the finished API | – |
| 5. End-to-end tests | Playwright journey plus the Bruno API collection (C-54) | – |
| 6. Review | Code review, security review against the module's risks, and a check that every AC-xxx is covered | Read the review summary |
| 7. Demo and sign-off | Short demo script you run on your laptop with `docker compose up` | **Accept or request changes** |

Rule: the API is finished and tested before the screens are built, so you can test every module through Swagger or Bruno even before its screens exist (C-54).

## 2. Module roadmap

Effort is in **focused working days** for one developer working with me. It's an estimate, not a promise; I'll re-estimate after module 1, when we know the real pace.

| # | Module | Main contents | Key risks tested | Blocking decisions | Effort |
|---|--------|---------------|-----------------|--------------------|--------|
| 0 | **Foundations** | Repository, Maven + Vite build into one JAR, Docker Compose, CI on GitHub Actions, error format, audit log, idempotency, security config, Swagger, Bruno skeleton, AGENTS.md | Build reproducible on a clean machine | None | 3–4 |
| 1 | **Ownership and setup** | Admin and organizer accounts, sign-in, tournaments, templates, all settings with impact preview, teams and logos, price groups, locks, viewer code, registration link, scorer login, admin delete | Tournament isolation, lock rules, credential resets | None (document 04 ready) | 8–10 |
| 2 | **Registration and payments** | Public registration form with photo, helper entry, cash verification, refunds, approvals with role choice, pool capacity and role feasibility, withdrawals and replacement list | Duplicate payment confirmations, private-data exposure, 49th approval blocked | None | 8–10 |
| 3 | **Auction and squads** | Sets and random draws, bid entry with feasibility engine and reasons, undo last bid, close and sale, Round 2 with automatic sales, top-ups, purses, squads, auction history, live feed (SSE) | Stale bids, double sales, competing sessions, invalid automatic allocations, top-up double credit, **800-player load test** (C-63) | None | 15–20 (largest) |
| 4 | **Fixtures and lineups** | Round-robin and knockout generation with recorded draw, playoffs, dates and courts, lineups, bowling-pattern check, walkovers, short-handed play | Pattern feasibility, bye rules | None (O-12 closed by C-69) | 6–8 |
| 5 | **Scoring and corrections** | Scorer screen (1D, 2D, Dot, Box Out, No-ball, Wide, Wicket), free hit, running, solo batter, Super Overs, suspension, corrections with pause, submission, return, Official results, reopening | Scorer permissions, one device per match, recalculation after corrections, worked examples (32/2 → 34/3) | None (O-13/O-14/O-15/R-01 closed by C-70 to C-73, 2026-12-15) | 15–20 |
| 6 | **Viewer portal and standings** | Viewer pages, big screen, standings and NRR, playoffs, leaderboards, qualification outlook, exports (PDF, Excel, share cards) | Private-data exposure, outlook speed at 32 teams, 300 concurrent viewers | None | 12–15 |
| 7 | **Staging rehearsal** | Oracle staging server, full tournament rehearsal (48-player auction, Round 2 automatic sales, corrections, Official results), load test, backup and restore drill | Everything end to end | Free subdomain provider (C-58) | 4–5 |
| 8 | **Production** | Release evidence, monitoring, rollback steps, go-live checklist | – | **Your separate deployment approval** | 1–2 |

**Total: roughly 72–94 working days.** At about 2 focused days a week alongside a job, that's around 8–11 months; at 5 days a week, around 4 months.

An **auction-ready milestone** comes after modules 0–3 plus the module 6 viewer pages for the auction. That lets you run a real auction before scoring is finished (about 36–46 days). I'd recommend aiming for that first, so you get real feedback early.

## 3. When the open decisions are needed

| Decision | Needed before | Ask when |
|---------|--------------|----------|
| O-12 short-side bowling | Module 4 design | Closed by C-69 (2026-12-14) |
| R-01 offline scoring | Module 5 design (changes the scoring API) | Closed by C-73 (2026-12-15) |
| O-13, O-14 correction knock-on effects | Module 5 design | Closed by C-70, C-71 (2026-12-15) |
| O-15 two courts at once | Module 5 design | Closed by C-72 (2026-12-15) |
| Free subdomain provider | Staging (module 7) | During module 6 |

I'll keep asking them one at a time, with a recommendation, as each module approaches.

## 4. Quality gates (every module)

- **All tests pass in CI:** unit, API with real PostgreSQL, frontend and end-to-end.
- **Every acceptance criterion for the module has at least one automated test**, and the test names include the AC ID (for example `AC_SET_01_teamCountChangeUpdatesPool`).
- **Coverage:** at least 90% of lines in the rules engines (feasibility, scoring, standings), 70% overall.
- **Security check:** no private fields in viewer responses, tournament isolation tests, rate limits, CSRF on.
- **Code quality:** no failing static checks (SpotBugs, ESLint, TypeScript strict).
- **Migrations:** Flyway migrations apply cleanly on an empty database and on the previous module's database.
- **Accepted by you** after the demo.

## 5. Environments and tools

| Environment | Where | When |
|-------------|------|------|
| Local | Your laptop: Docker Desktop, JDK 21+, Node 22 LTS, Git, IntelliJ IDEA Community or VS Code, Bruno | From module 0 |
| CI | GitHub Actions on your GitHub repository (free; no payment method on file) | From module 0 |
| Staging | Oracle Always Free server, second half of the free allowance | Module 7 (could be set up earlier for demos) |
| Production | Oracle Always Free server | Module 8, after your approval |

**What I can and can't run myself:** I can write all the code, unit tests and API tests, and run the Java and React unit tests in my working environment. My environment has no Docker, so the integration tests that start a real PostgreSQL (Testcontainers) and the full `docker compose up` must run on your laptop or in GitHub Actions. CI will run them on every change. For each demo, I'll give you the exact commands to run.

**What I need from you before module 0:**

1. Install Docker Desktop, JDK 21 (Temurin), Node 22 LTS, Git, and an editor on your laptop.
2. Create a GitHub repository (public gives unlimited free CI minutes; private is also free within GitHub's monthly allowance, with no payment method on file).
3. Tell me whether the code goes into this BoliBazz folder (next to `docs/`) or into a separate folder.

## 6. Working rhythm

- I build in small steps and keep the decision log and design documents in sync with the code.
- **Status after each step:** what's done, what's tested, anything blocked — kept current in [development-tracker.md](../development-tracker.md), updated automatically at each milestone (design approved, code and tests complete, demo run, your acceptance). No need to ask for a refresh; check that file for the current picture at any time.
- **Questions:** business questions always come to you one at a time, with a recommendation. Technical choices I make myself and list in the review summary.
- **Changes to a confirmed rule:** I stop and ask, then update requirements, acceptance criteria and tests together.
- **Approvals:** no deployment to any public server without your approval, and production needs its own separate approval (brief §12).

## 7. Immediate next steps

1. You approve the module 1 design (document 04) and this plan.
2. You complete the setup items in §5.
3. I build module 0 (foundations) and send you the first demo: an empty app that builds, runs with `docker compose up`, shows Swagger, and passes CI.
4. Module 1 starts.
