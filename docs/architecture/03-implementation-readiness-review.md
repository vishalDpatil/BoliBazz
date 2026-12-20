# BoliBazz – Architecture Implementation-Readiness Review

Version: 0.1 for owner review
Date: 2026-12-13
Status: **Review only. No code until the owner approves the architecture.**
Inputs reviewed: [requirements v1.2 (approved 2026-12-12)](../requirements/00-README.md), [decision log](../decision-log.md), [01 platform and hosting](01-platform-and-hosting-options.md), [02 technical architecture and cost](02-technical-architecture-and-cost.md).


> **Update 2026-12-13:** the proposals in this document are now decided. P-22 → C-54, P-23 → C-53, P-24 → C-56, P-25 → C-55, P-26 → C-52, P-27 → C-57, P-28 → C-58 (see the decision log). Hosting budget is a hard ₹0 (S-05). Where this document differs from the decision log, the decision log wins.

---

## 1. Verdict

**Not ready to start coding yet, but close.** The stack and hosting choices are settled enough to approve. Three things stop the first module (ownership and setup) from starting:

1. **One business decision is unanswered:** who can become an organizer, and how they recover a forgotten password (§5, O-16). It decides the login design, the first screens and the first database tables.
2. **The new hard ₹0 limit removes the optional paid domain** that documents 01 and 02 assumed. The app needs a free public hostname instead (§3.3, P-28). That affects login cookies, HTTPS and the registration links shared on WhatsApp.
3. **The low-level design for module 1 hasn't been written:** its tables, API contract and screen flow. The project rules require architecture approval before coding, so I'd produce these right after your answers, for module 1 only, and design later modules one at a time.

Nothing in the open items O-12 to O-15 or R-01 blocks module 1. They block the scoring module (module 5) and must be closed before its design.

## 2. Recommended setup (unchanged in substance, versions refreshed)

| Layer | Recommendation | Change from documents 01/02 |
|------|----------------|---------------------------|
| Backend | **Spring Boot, current 4.x line** (4.2.0 is the current release on spring.io), Java 21 or 25 LTS, Spring MVC + virtual threads, Spring Security, Flyway | Documents said "3.x". Start a new project on the current supported line so we don't begin with an upgrade. Exact versions are pinned when the project is generated. |
| Database | **PostgreSQL** (current supported major), same server as the app, in Docker. Photos and logos stored in the database (P-24). | None |
| Frontend | **React + TypeScript + Vite PWA**, built into the Spring Boot JAR: one deployable (P-22). TanStack Query, Tailwind CSS. | Use the current React major at project start instead of "React 18". |
| Live updates | **Server-Sent Events** with replay by sequence number, polling fallback, an idempotency key on every write (P-25) | None |
| Hosting | **Oracle Cloud Always Free Arm VM** (Mumbai or Hyderabad), Docker Compose: Caddy + app + Postgres (P-26) | Fallback Render + Neon (no card) kept, but see §3.2 |
| Hostname | **Free hostname, no paid domain** (P-28, new) | Replaces "optional own domain" |
| Backups | `pg_dump` nightly, after the auction and after each match day, to Oracle Object Storage + your Google Drive; per-tournament export/import (P-27) | None |

**Cost: ₹0 per month, with no optional extras.** Every paid alternative in document 02 §9.3 costs roughly ₹550–1,000 and is now ruled out outright.

## 3. Review findings

### 3.1 Consistent and ready

These parts of documents 01 and 02 hold up against the approved requirements and need no change:

- **Tournament isolation (C-01):** `tournament_id` is on every owned table, and repositories require it.
- **Exactly-once writes:** idempotency keys plus unique constraints for bids, sales, top-ups, balls and payments.
- **Stale bids:** row locks plus an expected-version check, with a clear "out of date" message.
- **Correction recalculation:** scorecards are rebuilt from deliveries, not patched.
- **Private data (C-47):** viewers get separate public read models (DTOs) that have no private fields at all.
- **Modular monolith package plan:** a single application split into separate modules, matching the build order in PRD §9.
- **Backup and restore plan:** includes a restore test in staging.

### 3.2 Changes needed because ₹0 is now a hard limit

| # | Finding | Fix |
|---|--------|-----|
| F-1 | Documents 01 §4.1 and 02 §9.1 list an "optional own domain" as a yearly cost inside a ₹100–500 ceiling. That ceiling no longer exists. | Remove the domain. Use a free hostname (§3.3). |
| F-2 | The ₹0 guarantee depends on **no paid upgrade anywhere**: Oracle stays a Free Tier account, GitHub keeps no payment method, and the fallback has no card on file. | Add these to the operations checklist as hard rules. |
| F-3 | The Render + Neon fallback is ₹0, but it sleeps after 15 minutes idle, may restart at any time, and Neon suspends until next month if 100 compute-hours or 5 GB of egress are used up. | Keep it only as the "Oracle sign-up failed" plan. It isn't a match-day plan. |

### 3.3 Free public hostname (new proposal P-28)

The app needs a stable HTTPS address for the PWA install, the registration link and secure login cookies.

| Option | Cost | Verdict |
|-------|------|---------|
| **Free dynamic-DNS subdomain** (for example `bolibazz.<free-dns-provider>`) pointing at the VM's public IP; Caddy gets a normal Let's Encrypt certificate | ₹0 | **Recommended.** Readable link to share on WhatsApp. The provider's free terms must be checked at setup; I haven't verified a specific provider. |
| **Raw IP address with a Let's Encrypt IP certificate** (generally available since January 2026; certificates last about 6 days and Caddy renews them automatically) | ₹0 | Fallback. Works without any third party, but the link is a bare number. Caddy needs an explicit `profile shortlived` setting and a recent release. |
| Paid domain | Yearly fee | Ruled out by the ₹0 limit |

Keep the VM's public IP stable: don't terminate and recreate the VM. A reboot keeps the IP. If Oracle's console shows a free reserved public IP in your limits, use it. I couldn't confirm the free reserved-IP allowance from the documentation, so check it under Limits, Quotas and Usage at sign-up.

### 3.4 Gaps to close before coding module 1

| Gap | What's needed | When |
|----|---------------|------|
| Organizer access model (O-16) | Your decision (§5) | **Now – blocking** |
| Free hostname (P-28) | Your approval | Before the first deployment; not needed for local coding |
| Module 1 LLD | Tables: organizer, tournament, rule set, team, logo, price group, settings template, audit log. Plus the REST API contract, validation rules and the rule-impact preview (for example 6 → 8 teams changes the pool from 48 to 64) | After O-16; for your approval |
| Module 1 screen flows | Sign in, tournament list and switcher, setup wizard, rule-impact preview, empty and error states | Same approval package |
| Project skeleton conventions | Repository layout, AGENTS.md, coding standards, CI pipeline, test strategy | Same approval package |
| Version pinning | Exact Spring Boot, Java, PostgreSQL, React and Caddy versions | When the project is generated |

### 3.5 Not blocking module 1 (tracked)

| Item | Blocks |
|-----|-------|
| O-12 short-side bowling, O-13/O-14 correction knock-on effects, O-15 two courts | Module 4 (lineups) and module 5 (scoring) |
| R-01 offline scoring queue | Scoring API and PWA storage design (module 5) |
| Load test for 300 viewers on the 1 OCPU / 6 GB VM | Staging (phase 4) |

## 4. Main match-day limitation

**The scorer and organizer need working internet at the venue.** All bids and balls are saved on the cloud server. If the venue Wi-Fi or mobile signal drops:

- The organizer can't record bids, and the scorer can't save balls until the connection returns. Under A-06 the screen shows that the last ball isn't saved and retries safely, without creating a duplicate.
- Remote viewers keep seeing the last confirmed state, then catch up automatically.
- Nothing is lost or double-counted, but play has to wait.

Example: at 32/2 after 3.4 overs, the signal drops for two minutes. The scorer can't enter 3.5 until the phone reconnects. Today the umpire waits, or the scorer notes the balls on paper and enters them once back online.

Mitigations at ₹0: the scorer uses their own mobile data, not venue Wi-Fi; carry a second SIM or hotspot; and adopt **R-01** (queue balls on the scorer's phone and sync later), which removes most of this limitation. R-01 is still your open decision. It doesn't block module 1, but it must be settled before scoring is designed.

Secondary limitations: a single free VM with no SLA (mitigated by tested backups and the laptop emergency procedure in document 01 §4.3), and no deployments on match days.

## 5. Decision that blocks module 1 (O-16)

**Who can become an organizer, and how is a forgotten password recovered?**

The PRD allows "one organizer, many tournaments", and A-03 left the login method to architecture. Under a hard ₹0 with no domain, sending password-reset emails is unreliable. Oracle's free email service sends from an approved address, but without a domain you control, receivers tend to treat it as spam.

| Option | What it means | Effect at ₹0 |
|-------|---------------|-------------|
| **A. Invite-only organizers (recommended)** | You, as platform owner, create organizer accounts. Each organizer gets a username and password. A forgotten password is reset by you from an admin screen. No public sign-up page. | No email needed. Smallest attack surface. Fits a local tool used by you and organizers you know. |
| B. Open sign-up with email + password | Anyone can register as an organizer; resets go by email | Needs reliable email delivery, which really needs a domain, so it conflicts with ₹0 |
| C. "Sign in with Google" | Organizers log in with their Google account; Google handles recovery | Free, but needs a stable HTTPS hostname registered with Google, plus a consent-screen setup |

Cricket example: Vikas runs a turf tournament and asks to use BoliBazz. Under A, you create his organizer account in a minute and send him the password on WhatsApp. If he forgets it, you reset it. Under B, he signs up himself but may never receive the reset email.

## 6. Decision-log changes made with this review

- **S-05:** "₹0 preferred, ceiling ₹100–500" superseded by **₹0/month hard limit**; C-50 updated.
- **P-28** (free hostname) and **O-16** (organizer access, blocking) added.
- P-22 to P-27 unchanged, apart from the version refresh noted in §2.

## Sources

- [Spring Boot project page (current release 4.2.0)](https://spring.io/projects/spring-boot)
- [Oracle Always Free Resources](https://docs.oracle.com/en-us/iaas/Content/FreeTier/freetier_topic-Always_Free_Resources.htm)
- [Oracle Email Delivery overview and limits](https://docs.oracle.com/en-us/iaas/Content/Email/Concepts/overview.htm)
- [Let's Encrypt: 6-day and IP address certificates generally available](https://letsencrypt.org/2026/01/15/6day-and-ip-general-availability)
- [Caddy issue #7399: IP certificates with the shortlived profile](https://github.com/caddyserver/caddy/issues/7399)
- [Oracle Public IP addresses](https://docs.oracle.com/en-us/iaas/Content/Network/Tasks/managingpublicIPs.htm)
