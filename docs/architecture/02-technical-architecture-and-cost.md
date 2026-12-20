# BoliBazz – Technical Architecture and Deployment Cost

Version: 0.1 draft for owner review
Date: 2026-12-13
Status: **Proposal – planning only.** Builds on [01-platform-and-hosting-options.md](01-platform-and-hosting-options.md) (P-22 to P-27). Nothing here is approved yet; no code or cloud resources exist.


> **Update 2026-12-13:** the proposals in this document are now decided. P-22 → C-54, P-23 → C-53, P-24 → C-56, P-25 → C-55, P-26 → C-52, P-27 → C-57, P-28 → C-58 (see the decision log). Hosting budget is a hard ₹0 (S-05). Where this document differs from the decision log, the decision log wins.

---

## 1. System at a glance

```mermaid
flowchart LR
  subgraph Phones and laptops
    O[Organizer<br/>PWA]
    S[Scorer<br/>PWA]
    V[Viewers / Big screen<br/>PWA]
    R[Player or helper<br/>registration form]
  end
  subgraph "Oracle Always Free VM (Arm, Mumbai/Hyderabad)"
    C[Caddy 2<br/>HTTPS :443<br/>Let's Encrypt]
    A[BoliBazz app<br/>Spring Boot 3 / Java 21<br/>React build inside JAR]
    P[(PostgreSQL 16)]
    B[backup cron<br/>pg_dump + rclone]
  end
  OS[(Oracle Object Storage<br/>20 GB free)]
  GD[(Owner's Google Drive<br/>15 GB free)]
  O -- HTTPS REST --> C
  S -- HTTPS REST --> C
  R -- HTTPS REST --> C
  V -- SSE stream / polling --> C
  C --> A
  A -- JDBC, HikariCP --> P
  B --> P
  B --> OS
  B --> GD
```

One VM, three containers (Caddy, app, Postgres) plus a backup job. One JAR serves the React PWA, the REST API and the live event stream.

## 2. Technology choices and versions

| Layer | Choice | Why |
|------|--------|-----|
| Runtime | **Java 21 LTS** (Eclipse Temurin, arm64 image) | Virtual threads make thousands of open SSE connections cheap |
| Backend | **Spring Boot 3.x**: Web MVC, Security, Data JPA, Validation, Actuator | Your fixed choice; MVC + virtual threads is simpler than WebFlux |
| DB access | Spring Data JPA (Hibernate) for CRUD; **jOOQ or plain JdbcTemplate** for the feasibility and standings queries | Complex queries stay readable SQL |
| Migrations | **Flyway** | Versioned, repeatable schema changes, also used by tests |
| Database | **PostgreSQL 16** | Transactions, row locks, unique constraints, JSONB for rule snapshots |
| Frontend | **React 18 + TypeScript + Vite**, React Router, **TanStack Query** (server state), **Zustand** (local UI state), **Tailwind CSS**, `vite-plugin-pwa` | Small, fast, mobile-first; built into `/static` of the JAR |
| Forms and validation | React Hook Form + Zod (client), Bean Validation (server) | Server is the authority; client gives instant feedback |
| Images | Thumbnailator or TwelveMonkeys (server-side resize to 256 px WebP/JPEG) | Stored in Postgres `bytea`, served with `Cache-Control` and ETag |
| Exports | OpenPDF (squads PDF), Apache POI (Excel), server-rendered PNG cards | All Java, no external services |
| Reverse proxy | **Caddy 2** | Automatic HTTPS, HTTP/2, gzip/zstd, no SSE buffering issues |
| Packaging | Docker + Docker Compose | Same stack on the VM, your laptop and staging |
| Tests | JUnit 5, **Testcontainers (Postgres)**, Spring MockMvc, Vitest + React Testing Library, **Playwright** (end-to-end), k6 (load) | Real Postgres in tests; scripted 48-player auction |
| CI/CD | GitHub Actions | Free on public repos; see cost §9 |

## 3. Backend structure: a modular monolith

One Spring Boot application, split into packages with clear boundaries (enforced with **Spring Modulith** or ArchUnit tests). It's simpler to run than microservices, but each module can be tested on its own.

```
com.bolibazz
├── shared        (tournament context, idempotency, audit, events, errors)
├── identity      (organizer accounts, scorer logins, viewer codes, sessions)
├── tournament    (setup, rules, reuse templates, teams, logos, impact preview)
├── registration  (applications, photos, cash payments, refunds, approval)
├── auction       (sets, draws, bids, feasibility engine, Round 2 auto-sales, top-ups)
├── squad         (composition, purse ledger, replacements)
├── fixture       (generation, schedule, lineups, walkovers)
├── scoring       (balls, innings state machine, corrections, scorecards)
├── standings     (points table, NRR, playoffs, leaderboards, outlook)
├── viewer        (public read models, SSE stream, big screen)
└── export        (PDF, Excel, share cards, tournament export/import, backups)
```

Each module has `api` (REST controllers + DTOs), `domain` (entities, rules), `app` (services and transactions) and `infra` (repositories). Business rules such as the auction feasibility check and the scoring engine are **plain Java with no Spring or database dependencies**, so they can be unit-tested with hundreds of cricket scenarios in milliseconds.

## 4. Data model (core tables)

Every tournament-owned table has `tournament_id` as part of its foreign keys and indexes. Every query goes through a repository that requires a tournament ID, so tournament isolation (C-01) can't be skipped by accident.

| Area | Main tables |
|------|-------------|
| Identity | `organizer`, `scorer_login` (one per tournament), `viewer_code`, `session` (Spring Session JDBC) |
| Setup | `tournament`, `rule_set` (JSONB snapshot, locked at auction start), `team`, `team_logo`, `price_group`, `settings_template` |
| Registration | `application`, `player_photo`, `payment` (fee/refund ledger), `approval` |
| Auction | `auction`, `auction_set`, `auction_lot` (player on the block, `version`), `bid`, `sale` (UNIQUE player per tournament), `topup_activation` (UNIQUE sequence per auction), `purse_ledger` |
| Fixtures | `fixture`, `lineup`, `lineup_player`, `toss` |
| Scoring | `innings`, `delivery` (UNIQUE `innings_id, seq`), `correction_request`, `scorecard_submission`, `result` |
| Derived | `batting_figure`, `bowling_figure`, `standing_row`, `leaderboard_row` (all rebuilt from source rows) |
| Platform | `idempotency_key` (UNIQUE `tournament_id, key`), `tournament_event` (sequence per tournament), `audit_log` |

**Source of truth vs derived data.** Deliveries, bids, sales and payments are append-only facts. Scorecards, player figures, standings and leaderboards are **recomputed from those facts**. A box-cricket innings of 30–60 deliveries replays in microseconds, so after an approved correction the app simply rebuilds the affected innings and everything downstream. This makes "score recalculation after corrections" (brief §11) correct by design rather than by patching numbers.

## 5. Correctness under concurrency

These are the risks the brief asks architecture to cover, and how each is handled.

| Risk | Mechanism |
|------|----------|
| Repeated tap or retried request (duplicate bid, ball, top-up, payment confirmation) | Client generates a UUID **idempotency key** per action. The server stores the key and response in the same transaction; a repeat returns the stored response and changes nothing. |
| Stale bid (organizer's screen shows 120, someone else already recorded 130) | Each bid request carries the **expected current bid and lot version**. The service locks the lot row (`SELECT … FOR UPDATE`), compares, and rejects with "Bid is out of date: current bid is 130 by Kings". |
| Two browser sessions recording at once | Same row lock + version check; the second request gets a clear conflict message and the screen refreshes. |
| Double sale | `sale` has a UNIQUE constraint on (tournament, player); closing a lot is one transaction with the lot lock. |
| Top-up credited twice or over the limit | Activation number is UNIQUE per auction and checked against the max in the same transaction; all team purses are credited in that one transaction. |
| Invalid automatic Round 2 allocation | The allocator is a pure function: it searches (backtracking over remaining players × eligible teams) for an assignment that satisfies purse, squad size and role min/max for **all** remaining sets, then picks randomly among valid ones using a recorded seed. The result is re-validated before commit. 48 players and 6 teams is a tiny search. |
| Bid feasibility ("block bids that make the auction impossible") | Same engine: after a hypothetical bid, can every remaining player still be placed within all purses, squad sizes and role limits, with every remaining player charged at least their base price? It returns the specific reason when the answer is no. |
| Ball recorded twice or out of order | Scorer sends the expected next `seq`; UNIQUE (`innings_id`, `seq`) plus the idempotency key. |
| Scoring while a correction is pending (C-44) | Innings state machine: `LIVE → PAUSED_FOR_CORRECTION → LIVE`. New balls are refused while paused. |
| Scorer permissions | Scorer session is bound to one tournament; method-level security checks the tournament and role on every endpoint; only one live match per scorer (C-36). |
| Private data exposure | Viewer endpoints use separate **public read DTOs** that have no contact, fee, refund or pending fields at all. Tests assert that the viewer JSON never contains those field names. |

## 6. Live updates (SSE) in detail

1. Every state change writes its row(s) **and** a `tournament_event` row (`tournament_id`, `seq`, `type`, small JSON payload) in the same transaction.
2. After commit (`@TransactionalEventListener(AFTER_COMMIT)`), the app pushes the event to an in-memory hub that holds the open SSE connections for that tournament.
3. Viewer opens `GET /api/v/{viewerCode}/stream` with `Last-Event-ID`. The server replays missed events from the table, or sends a fresh snapshot if more than ~500 behind.
4. Heartbeat comment every 25 s; Caddy is configured with `flush_interval -1` so events aren't buffered.
5. If SSE fails (proxy, network), the client switches to `GET …/snapshot?since=seq` every 3–5 s.

Payload sizes are small: a bid event is about 200–400 bytes, a ball event about 500 bytes including the updated score summary.

## 7. Security and authentication

| Item | Design |
|------|-------|
| Organizer login | Email + password (Argon2id hashes via Spring Security). Optional email one-time code later (Oracle Email Delivery gives 3,000 free emails/month). |
| Scorer login | Username + password created by the organizer, scoped to one tournament; organizer can reset or disable it (C-39). |
| Viewer access | Random 8–10 character code mapped to a read-only tournament scope; organizer can regenerate it, which invalidates the old one. |
| Sessions | Server-side sessions in Postgres (Spring Session JDBC), cookie `HttpOnly; Secure; SameSite=Lax`; CSRF protection on all writes. |
| Brute force | Bucket4j rate limits on login, viewer-code entry and registration submit. |
| Uploads | Size limit 5 MB, content-type sniffing, re-encode every image server-side (strips EXIF/GPS metadata). |
| Server hardening | Only ports 80/443 open in the Oracle security list; SSH by key only; Postgres not exposed outside Docker; secrets in a root-only `.env` file. |

## 8. Deployment topology and operations

### 8.1 Sizing on the Oracle Always Free allowance (2 OCPU / 12 GB Arm in total)

| VM | Size | Contents | Memory plan |
|----|------|---------|-------------|
| **prod** | 1 OCPU, 6 GB, 50 GB boot volume | Caddy, app, Postgres, backup cron | JVM heap 1.5 GB (`-Xms1536m -Xmx1536m`), Postgres `shared_buffers` 1 GB, OS + cache the rest. Steady memory above 20% avoids idle reclamation. |
| **staging** (from Phase 4) | 1 OCPU, 6 GB, 50 GB | Same stack, restore tests, rehearsals | Can be stopped when not needed |

Capacity check for the PRD target (300 viewers per tournament, 10 live tournaments): 3,000 open SSE connections on virtual threads use roughly 100–300 MB of heap; the bottleneck would be bandwidth, not CPU. To be confirmed with a k6 load test in staging.

### 8.2 Build and release pipeline

```
git push main
  → GitHub Actions (ubuntu runner)
      1. npm ci && npm run build        (React → app/src/main/resources/static)
      2. ./mvnw verify                   (unit + Testcontainers integration tests)
      3. Playwright smoke tests against the built JAR
      4. Upload bolibazz.jar as a release artefact
  → Manual "Deploy" workflow (approval required)
      5. scp JAR to VM over SSH (key in GitHub secrets)
      6. ssh: backup DB → docker compose up -d app → health check /actuator/health
      7. On failure: restore previous JAR (kept as bolibazz-previous.jar)
```

Java bytecode is platform-independent, so the JAR built on the x86 GitHub runner runs unchanged on the Arm VM inside an `eclipse-temurin:21-jre` arm64 image. No slow cross-architecture Docker builds are needed. Flyway migrations run on app start and are written to be backward-compatible, so rollback means swapping the JAR (and, if a migration was destructive, restoring the pre-deploy backup). **No deploys on match days**; production deploys need your approval (brief §12).

### 8.3 Monitoring

| What | Tool | Cost |
|-----|------|------|
| VM CPU, memory, disk, network | Oracle Monitoring + Notifications (email alarms) | Always Free |
| App health | Spring Actuator `/health`, checked by a cron job and an Oracle alarm | Free |
| Logs | Docker JSON logs with rotation (10 MB × 5 files per container) | Free |
| Backups | Backup job emails failure and size; weekly restore spot-check on staging | Free |

### 8.4 Backups

`pg_dump -Fc` nightly at 02:00 IST, after the auction closes and after each match day. Copies go to Oracle Object Storage and Google Drive (via `rclone` with your own Google login). Retention: 14 daily + 8 weekly. A dump of a full season is expected to be a few MB to tens of MB (photos included). Per-tournament export/import as described in document 01 §6.

## 9. Deployment cost

All prices from official pages read on 12–13 December 2026. Conversions use **US$1 ≈ ₹92.5** (mid-December 2026 market rate). Rupee figures are rounded and will move with the exchange rate. Indian GST or card forex fees on any foreign charge are extra.

### 9.1 Recommended setup (Oracle Always Free)

| Item | Allowance used | Monthly cost |
|------|----------------|--------------|
| Compute: 2 × Arm VM (1 OCPU / 6 GB each) | Exactly the 2 OCPU / 12 GB Always Free limit | ₹0 |
| Block storage: 2 × 50 GB boot volumes | 100 of 200 GB | ₹0 |
| Volume backups | Up to 5 | ₹0 |
| Object Storage for DB backups | Well under 20 GB and 50,000 requests/month | ₹0 |
| Outbound data | Estimated 2–10 GB per tournament vs 10 TB/month allowance | ₹0 |
| Monitoring, notifications, email delivery | Within Always Free limits | ₹0 |
| HTTPS certificates (Let's Encrypt via Caddy) | – | ₹0 |
| GitHub repository + Actions | Public repo: standard runners free. Private repo: US$12/month of included compute (≈ 2,000 Linux minutes at US$0.006/min); with **no payment method on file, usage is blocked instead of billed** | ₹0 |
| Google Drive for off-site backups | Within the 15 GB personal allowance | ₹0 |
| **Recurring total** | | **₹0 / month** |
| Optional: own domain name | Yearly registrar fee (price not verified; check at purchase) | Fee ÷ 12, expected to fit inside the ₹100–500 ceiling |

**Bandwidth estimate behind the "₹0".** One auction with 300 remote viewers: about 500 bid/sale events × 0.4 KB × 300 ≈ 60 MB; first page load (PWA bundle ≈ 300 KB compressed, plus about 2 MB of photos) × 300 ≈ 700 MB. A 15-match league with 200 viewers per match, about 60 balls × 2 innings × 0.5 KB × 200 per match ≈ 12 MB per match. Total: roughly **1–3 GB per tournament**, which is under 0.1% of Oracle's 10 TB monthly allowance.

### 9.2 One-time and hidden costs (recommended setup)

| Item | Cost |
|------|-----|
| Oracle sign-up card verification | Temporary authorization hold, released by your bank in 3–5 days; not a charge |
| US$300 / 30-day trial credit | Excluded from the estimate. Create only resources marked "Always Free-eligible" so nothing is reclaimed or billed when the trial ends |
| Your time | Initial VM setup and hardening about half a day; monthly: log into the Oracle console once, check backup emails |

### 9.3 Alternatives priced for comparison

| Option | Monthly estimate | Fits ₹0? | Fits ₹100–500? | Main catch |
|-------|------------------|---------|---------------|-----------|
| **Oracle Always Free** (recommended) | ₹0 | Yes | Yes | Idle reclamation and 30-day account inactivity rules; card needed to sign up |
| **Render free web + Neon free Postgres**, no card on file | ₹0 | Yes | Yes | App sleeps after 15 min (about 1 min to wake); may restart any time; Neon suspends until next month if 100 CU-hours or 5 GB egress run out |
| **Fly.io**: app 1 GB (US$6.70) + Postgres on a 256 MB machine (US$2.19) + 3 GB volume (US$0.45) | US$9.34 ≈ **₹865** | No | **No** | Over US$5, so the Free plan converts to Pay As You Go and the whole month is billed; India egress US$0.12/GB |
| Fly.io: same but app on 512 MB (US$3.69) | US$6.33 ≈ **₹585** | No | **No**, just over | Spring Boot in 512 MB is tight; still over the US$5 allowance |
| Fly.io with managed Postgres Developer plan: app 1 GB + MPG (US$4) | US$10.70 ≈ ₹990 | No | No | As above |
| **Hetzner Cloud** Regular Performance (smallest) | from €5.49 + VAT, roughly ₹600–700 | No | No | No India region (nearest Singapore); paid from day one |
| Koyeb free web + external DB | ₹0 if you stay on the free instance | Possible | Possible | 0.1 vCPU is very slow for Spring Boot; US$29 card hold; sign-up defaults to paid Pro plan, so you must downgrade |

So the only options inside your ceiling are the two ₹0 setups. Every paid single-server option that can run Spring Boot plus Postgres reliably costs roughly ₹550–1,000 a month, above your ₹500 limit.

### 9.4 Charge triggers to guard against

| Trigger | Guard |
|--------|-------|
| Upgrading the Oracle account to Pay As You Go | Don't. The Free Tier account can't create paid resources at all, which acts as a hard spending cap. |
| Creating Oracle resources outside the home region or without the "Always Free" label | Ops checklist; compartment quota set to the Always Free limits |
| GitHub Actions with a card on file | Keep no payment method on GitHub, or set a US$0 budget |
| Render/Neon fallback with a card on file | Keep no card on file; overages then suspend instead of billing |

## 10. Development environment (₹0)

Your laptop runs the same `docker-compose.yml` (Postgres + app) plus `npm run dev` for hot-reloading React. Requirements: Docker Desktop (free for personal use; check its licence terms if used inside a larger company), JDK 21, Node 22 LTS, IntelliJ IDEA Community or VS Code. The laptop stack doubles as the emergency match-day fallback described in document 01 §4.3.

## 11. Open technical points for Phase 2

1. Confirm hosting (P-26) so the Oracle home region can be chosen; it can't be changed later.
2. R-01 (offline scoring queue on the scorer's phone) changes the scoring API (batched, idempotent uploads) and the PWA storage design; decide before the scoring LLD.
3. Domain name or free subdomain, which affects the PWA install URL and the registration links shared on WhatsApp.
4. Public or private GitHub repository (both are ₹0 under the rules above; public gives unlimited free CI minutes but exposes the code).

## Sources

- [Oracle Always Free Resources](https://docs.oracle.com/en-us/iaas/Content/FreeTier/freetier_topic-Always_Free_Resources.htm) · [Oracle Free Tier FAQ](https://www.oracle.com/cloud/free/faq/)
- [GitHub Actions billing](https://docs.github.com/en/billing/concepts/product-billing/github-actions)
- [Fly.io Resource Pricing](https://docs.fly.io/about/pricing) · [Fly.io Free Plan](https://docs.fly.io/about/free-plan)
- [Render – Deploy for Free](https://render.com/docs/free) · [Neon Plans](https://neon.com/docs/introduction/plans)
- [Koyeb Pricing FAQ](https://www.koyeb.com/docs/faqs/pricing) · [Hetzner Cloud](https://www.hetzner.com/cloud)
- Exchange rate: [Xe USD/INR](https://www.xe.com/en-us/currencycharts/?from=USD&to=INR), [Yahoo Finance USD/INR](https://finance.yahoo.com/quote/INR=X/history/)
