# BoliBazz – Product Requirements Document (PRD)

Version: 1.2 draft for requirements approval (v1.1 plus C-45 to C-49)
Date: 2026-12-12
Status: **Awaiting owner approval** (Phase 1 – Requirements); open decisions in §8
Related: [Business rules](02-business-rules.md) · [Workflows](03-workflows.md) · [Edge cases](04-edge-cases.md) · [Acceptance criteria](05-acceptance-criteria.md) · [Decision log](../decision-log.md)

---

## 1. Product summary

BoliBazz is a mobile-friendly progressive web app (PWA) for running local box-cricket tournaments from start to finish. One organizer sets up a tournament, collects player registrations and cash fees, builds teams through an IPL-style auction using virtual points, generates fixtures, and runs live ball-by-ball scoring through a dedicated scorer login. Viewers follow the auction, scores, results and standings with a viewer code.

The name comes from *boli* (bid) and *bazaar* (market), reflecting the auction at the heart of the product.

## 2. Problem and goals

Local box-cricket organizers today juggle spreadsheets, WhatsApp groups, paper auction sheets and paper scorebooks. Common problems are auctions that end with teams unable to complete their squads, disputes over who bid what, lost or inconsistent scorecards, and standings calculated by hand.

| Goal | Measure of success |
|------|--------------------|
| G1. Every auction finishes with valid, full squads | 100% of completed auctions end with every squad full, every role limit met, and no negative purse |
| G2. Organizer can run a tournament from a phone | All organizer, scorer and viewer tasks are usable on a 360 px-wide screen |
| G3. Trustworthy, transparent results | Every bid, sale, ball, correction and decision is recorded with who and when; viewers see the same data the organizer approved |
| G4. Fast, low-effort live scoring | Scoring tap-count target is set in §6 (proposed) |
| G5. Low running cost | Hosting fits a small budget (target to be confirmed in architecture with verified provider pricing) |

## 3. Personas

**Organizer – "Vikas", 34, runs weekend tournaments at a local turf.** Owns several tournaments a year, sometimes two at once. Handles cash personally and wants a clear record of who paid. Runs the auction live in front of 30–60 people, entering bids from a phone or laptop. Needs the app to stop mistakes before they happen and to explain why something is blocked.

**Scorer – "Neha", 22, volunteer scorer.** Scores every match of a tournament from a phone held in one hand at the side of the box. Needs big buttons, an obvious undo path (through correction requests), and no complicated menus.

**Player – "Rahul", 26, office worker.** Registers through a link shared on WhatsApp, pays cash to the organizer, and wants to know whether he's approved, which team bought him, and when his matches are.

**Helper – "Rahul's friend".** Fills in the form for a player who isn't comfortable with apps.

**Viewer – family, friends, team supporters.** Use the viewer code to watch the auction and live scores, and to check results and standings. They don't log in and must never see private data.

## 4. Roles and permissions

| Capability | Organizer | Scorer | Player / helper | Viewer |
|-----------|:---------:|:------:|:---------------:|:------:|
| Create tournaments, teams, logos, rules | ✔ | | | |
| Reuse settings from another tournament | ✔ | | | |
| Submit a registration | | | ✔ | |
| See registrations, contact details, payments, refunds | ✔ | | | |
| Verify cash fee, approve players, assign roles | ✔ | | | |
| Record bids, undo the latest bid before closing (C-35), close players, run rounds, activate top-ups between players (C-41) | ✔ | | | |
| See live bids, purses, sales, squads | ✔ | ✔ (read-only) | | ✔ |
| Set fixture date/time/court, lineups, walkovers, suspensions, abandonments | ✔ | | | |
| Create, reset or disable the scorer login; regenerate the viewer code (C-39) | ✔ | | | |
| Record toss and score a fixture (one live match per scorer login, C-36; organizer-entered balls labelled, C-37) | ✔ | ✔ | | |
| Propose a correction to a recorded delivery — live, between innings, after submission or after Official (C-33) | | ✔ | | |
| Approve or reject a correction; approve a result as Official; return a submitted scorecard to the scorer (C-34); reopen an Official result | ✔ | | | |
| Submit a final scorecard | | ✔ | | |
| See live scorecards, ball history, results, standings, fixtures | ✔ | ✔ | | ✔ |
| See leaderboards, qualification outlook, Big screen display (C-45, C-48, C-49) | ✔ | ✔ | | ✔ |
| Upload a photo with the registration (C-47) | | | ✔ | |
| Replace or remove a player photo | ✔ | | | |
| Download squads PDF, share cards, team cards (C-46; viewer access is P-16) | ✔ | | | (P-16) |
| Download the Excel workbook (C-46) | ✔ | | | |

Rules: each tournament has exactly one owner (organizer). An organizer may own several tournaments at once and edits one at a time, switching between them. Every piece of tournament data (players, teams, rules, access, bids, scores, payments) is isolated to its tournament. The registration URL and the viewer code are separate entry points. The earlier idea of several staff editors is superseded. The scorer login can have only one match in progress, on one device (C-36). If two courts run at the same time, the organizer scores the second match (C-37); whether that is acceptable is open item O-15.

## 5. Scope

### 5.1 MVP (in scope)

1. **Organizer account and tournament workspace**: create, switch between and reuse settings across multiple tournaments; tournament progress overview showing the next valid step.
2. **Tournament setup**: format (league, knockout, league plus playoffs), team count, exact squad size, team names and logos, purse, role minimums and maximums, base price, optional price groups, minimum bid increment, top-up terms, playing-side size, overs, bowling pattern, last-batter rules, free hit, tie policy, league points, tie-breaker order, round-robin type, playoff format, registration fee and refund policy. Instant impact preview of every change.
3. **Registration and cash payments**: public registration URL, self or helper entry, manual cash verification, refunds, private payment records.
4. **Approval**: role assignment from declared skills, pool capacity and role-feasibility checks, withdrawals and replacements.
5. **Auction**: random set and player draw, manual bid entry with feasibility checks and explanations, undo of the latest bid before closing, two rounds, automatic Round 2 sales, paid purse top-ups between players, auction history, live viewer display.
6. **Squads and purses**: composition by role, purse history, post-auction replacements.
7. **Fixtures**: system-generated round-robin (single or double), knockout bracket with recorded draw and odd-count byes, playoff formats; date, time and court editing.
8. **Lineups and match setup**: playing-side selection, bowling-pattern feasibility, short-handed play (one player short), walkovers, reduced overs before the toss.
9. **Live scoring**: 1D, 2D, Dot, Box Out, No-ball, Wide, Wicket controls (no 6), running between wickets, free hit, solo last batter with pairs-only option, Super Overs (repeated until a winner), suspension and resumption; one live match per scorer login.
10. **Corrections and official results**: scorer correction proposals at any stage, play stopping while a live correction is pending, organizer decisions, final scorecard submission, return to scorer, organizer approval, reopening Official results with bracket protection.
11. **Standings and playoffs**: points table, NRR, tie-breakers, automatic playoff and knockout progression, and a **qualification outlook** once half the league matches are Official (C-49).
12. **Viewer portal**: read-only auction, squads, fixtures, live scorecards, ball history, results, standings, bracket, leaderboards and qualification outlook, plus a **Big screen** layout for a TV or projector during the auction (C-45).
13. **Audit history** for all money, auction, scoring and result decisions.
14. **Player photos** collected on the registration form and shown after approval (C-47).
15. **Exports and share cards**: team-wise squads PDF, Excel workbook, sold-player and team squad cards (C-46).
16. **Leaderboards**: Most runs, Most wickets and MVP, updated after every Official result (C-48).

### 5.2 Required workspace views (Brief §11)

The organizer workspace includes views for: tournaments; teams and logos; players; registrations; cash payments and refunds; approval capacity; role allocations; price groups; auction sets and rounds; bids; sales (including automatic sales); squad composition; purses; top-ups; fixtures; lineups; live scorecards; corrections; standings; qualification outlook; leaderboards; exports and share cards; big-screen display; tournament progress (with the next valid step); and deployment planning. Each view shows validation and summaries immediately, explains any blocked action, and has designed empty and error states (detailed in Phase 2).

### 5.3 Future scope (not in MVP)

| Item | Reason deferred |
|------|-----------------|
| DLS target revision for interrupted matches | Complexity and licensing; MVP uses suspend or abandon (C-18) |
| Group stages | Adds group setup and cross-group seeding (C-22) |
| Automatic time-slot scheduling | Needs match length, courts and rest-gap settings |
| Online payments (UPI or cards) | MVP is cash only with manual verification |
| Team-manager or captain logins, extra staff editors | Superseded by single owner plus scorer for MVP |
| Player career statistics across tournaments | Not required for running a tournament; match figures and tournament leaderboards (C-48) are in MVP |
| Notifications (SMS, WhatsApp, push) | Cost and integration effort |
| Offline-first scoring with sync | To be assessed in architecture; see assumption A-06 |
| Multi-language interface | English first |
| PDF or image export of match scorecards | Nice to have (squad exports and share cards are in MVP, C-46) |
| Streaming overlays (OBS, YouTube) and bid timer | Seen in competitor tools; not needed to run a tournament (see research/competitor-review.md) |
| Team-owner bidding from phones | Organizer enters all bids (C-04); revisit after MVP |

## 6. Non-functional requirements (proposed targets, confirm at approval)

| Area | Requirement |
|------|-------------|
| Platform | Installable PWA; mobile-first layouts from 360 px wide; works on current Chrome (Android) and Safari (iOS), and desktop browsers |
| Accessibility | WCAG 2.1 AA: colour contrast, labelled controls, focus order, touch targets at least 44 × 44 px; scoring and bidding never rely on colour alone |
| Scoring effort | A scorer records an ordinary delivery in no more than 2 taps after selecting batters and bowler |
| Live updates | Viewers see a new ball, bid or sale within about 3 seconds on a normal mobile connection |
| Load | At least 300 concurrent viewers per tournament and 10 concurrently live tournaments without degradation (sizing assumption, to be validated in staging) |
| Consistency | Bids, sales, top-ups, payments and ball entries are processed exactly once, even with repeated taps, retries, or two browser sessions open |
| Privacy | Contact details, pending registrations, fees, refunds and top-up cash records are visible only to the organizer. Player photos become visible to viewers only after approval (C-47). Exports and share cards contain public data only (C-46) |
| Big screen | Readable from about 10 m on a 1080p TV or projector in landscape; keeps the screen awake where the browser allows |
| Outlook calculation | The qualification outlook is recalculated within a few seconds of each Official result, including 8-team double round-robins (sizing to be confirmed in architecture) |
| Security | Organizer and scorer logins protected against brute force; viewer code grants read-only access to one tournament only; organizer can regenerate the viewer code and reset the scorer login |
| Audit | Every financial, auction, scoring and result action records actor, time, before and after values |
| Data protection | Daily backups with a tested restore; retention policy to be agreed in architecture |
| Cost | Low monthly running cost; provider pricing and free-tier limits verified during operations planning |
| Stack preference | Java Spring Boot, React with TypeScript, PostgreSQL (architecture phase) |

## 7. Assumptions to confirm at approval

These fill gaps the discovery questions didn't cover. Each one is a reasonable default you can accept or change during review. Items marked **Confirmed** were decided in the owner review on 2026-12-12 and are recorded in the decision log.

| ID | Assumption |
|----|-----------|
| A-01 | Currency is Indian rupees for cash; virtual points are whole numbers. |
| A-02 | Payment must be verified before a player can be approved. Submission, payment verification and approval are still separate recorded events. |
| A-03 | Organizer login uses mobile number or email with a password (or one-time code); the method is chosen in architecture. The scorer login is a username and password created by the organizer, scoped to one tournament. |
| A-04 | **Confirmed (C-37).** The organizer may score a match; organizer-entered balls are labelled, and corrections to them use the same proposal-and-approval record. |
| A-05 | The toss (winner and choice) is recorded by the scorer or organizer before the first ball. Walkovers and reduced overs must be set before the toss is recorded. |
| A-06 | The MVP needs a mobile data connection during scoring. If the connection drops, the scorer screen queues the unsent delivery locally in a small FIFO retry queue (`localStorage`), shows that it isn't saved yet, pauses further ball entries until synced, and retries safely without creating a duplicate. Full offline-first scoring and multi-device sync remain future scope (see C-73, BR-SCO-13a). |
| A-07 | Player match figures shown: runs, balls, 1D/2D counts, dismissal for batters; overs, runs conceded, wickets, wides, no-balls for bowlers. |
| A-08 | Registration closes when the organizer closes it or when the auction starts. Pending paid applicants stay on the replacement list until the organizer releases them (C-30). |
| A-09 | Viewers need only the viewer code; there's no viewer account. |
| A-10 | Tournament data is kept after completion for read-only viewing; deletion and retention periods are decided in architecture. |
| A-11 | **Confirmed (C-42).** On a legal delivery or a no-ball that doesn't reach a 1D/2D zone, batters may run; completed runs go to the batter and odd runs change ends. |
| A-12 | **Dismissal types** behind the Wicket button: Bowled, Caught, Run-out, Stumped and Hit wicket, plus Box Out as its own button. Bowler credit follows the MCC Laws (no credit for run-outs). LBW isn't offered. On a no-ball or free hit, only run-out is offered. |
| A-13 | **Confirmed (C-38).** Auction-related settings (squad size, role limits, purse, base and group prices, increment, top-up terms) lock when the auction starts, together with the fixture settings (C-31). |
| A-14 | **Confirmed (C-40).** The scorer has a **Dot** control for a legal delivery with no runs and no wicket. |
| A-15 | Super Over nominations (3 batters, 1 bowler per team, C-17) are entered by the scorer from the match lineups, as told by each team. |
| A-16 | Ball-by-ball statistics follow standard practice (C-14): all wide runs and no-ball penalties are charged to the bowler; a wide isn't a ball faced; a no-ball is a ball faced; run-outs aren't credited to the bowler. Deliveries bowled in an abandoned match stay in player figures; a both-absent walkover counts as Played for both teams. |

## 8. Open decisions

| ID | Decision needed |
|----|-----------------|
| O-12 | A team playing one short can't cover the bowling pattern (for example 7 players, 8 fresh-bowler overs). Your answer "batsman can bowl" is already allowed and doesn't close the gap: allow one player a second, non-consecutive over, treat it as a walkover, or something else? |
| O-13 | A correction shows an innings should have ended earlier (target reached or last wicket fell sooner), or makes a later over's bowler illegal. Proposal: later balls are voided with organizer approval. |
| O-14 | A correction reopens innings 1 (C-32) after innings 2 has started. What happens to innings 2 balls already recorded? |
| O-15 | Two courts at once: with one scorer login limited to one live match, the organizer must score the second match. Is that acceptable? |
| P-15 to P-21 | Details for the features added on 2026-12-12 (match big screen, viewer downloads, photo required, leaderboard order, MVP formula, "how much needed", outlook outside league plus playoffs). Recommendations are in the decision log. |

## 9. Delivery phases (from the project brief)

1. **Requirements** – this package; ends with your approval.
2. **Architecture and UX** – HLD, LLD, ER diagram, database and API design, authorization model, live-update approach, screen flows, operating cost estimate; ends with your approval.
3. **Build module by module** – ownership and setup → registration and payments → auction and squads → fixtures and lineups → scoring and corrections → viewer portal and standings.
4. **Staging rehearsal** – full tournament including the 48-player auction, Round 2 automatic sales, corrections, official results, concurrent viewers and a backup restore.
5. **Production** – release evidence, costs, monitoring, rollback; needs your separate explicit approval.
