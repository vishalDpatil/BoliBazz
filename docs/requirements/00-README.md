# BoliBazz – Requirements Package

Phase 1 – Requirements · Version 1.2 draft (v1.1 plus five owner-requested features) · 2026-12-12
**Status: Approved by the owner on 2026-12-12** (requirements and MVP acceptance criteria). Unanswered P-15 to P-21 are accepted as recommended. O-12 to O-15 remain open and must be resolved before the affected module designs are finalized. Phase 2 (architecture and UX) is next.

| File | Contents |
|------|----------|
| [01-prd.md](01-prd.md) | Product summary, goals, personas, roles and permissions, MVP scope, required workspace views, future scope, non-functional targets, assumptions (A-01 to A-16), open decisions, delivery phases |
| [02-business-rules.md](02-business-rules.md) | All business rules by module (BR-xxx-nn), each traced to the brief, the decision log or an assumption, with Proposed and Open items marked |
| [03-workflows.md](03-workflows.md) | Tournament, player, auction, match, scoring, correction and replacement workflows (Mermaid diagrams) |
| [04-edge-cases.md](04-edge-cases.md) | 52 edge cases, including every QA-focus risk named in the brief |
| [05-acceptance-criteria.md](05-acceptance-criteria.md) | 149 testable Given/When/Then criteria (AC-xxx-nn), including the two worked review tests (AC-RND-08, AC-COR-08) |
| [../decision-log.md](../decision-log.md) | Decision history: Confirmed (C-01 to C-49), Proposed (P-15 to P-21), Open (O-12 to O-15) and Superseded (S-01 to S-04) |

## What changed in version 1.2

After the competitor review (`../research/competitor-review.md`), the owner added five features on 2026-12-12:

| Decision | Summary | New rules |
|----------|---------|-----------|
| C-45 | Big-screen auction display for a TV or projector | BR-DSP-01 to 05 |
| C-46 | Team-wise squads PDF, Excel workbook, sold-player and team share cards | BR-EXP-01 to 06 |
| C-47 | Player photo on the registration form, public only after approval | BR-REG-06 to 08 |
| C-48 | Most runs, Most wickets and MVP leaderboards, updated after every Official result | BR-LDR-01 to 05 |
| C-49 | Qualification outlook for every team once half the league matches are Official | BR-QUA-01 to 08 |

Details still to confirm are P-15 to P-21 (below).

## What changed in version 1.1

The owner review on 2026-12-12 found unconfirmed rules written as approved, six conflicts and nine missing requirements. All have been fixed, and these decisions were recorded:

| Decision | Summary |
|----------|---------|
| C-32 | A correction that shows an innings ended by mistake restores the innings, and the remaining balls are played |
| C-33 | The scorer may propose corrections at any stage, including after Official; nothing changes until the organizer approves (supersedes S-04) |
| C-34 | The organizer may return a submitted scorecard to the scorer |
| C-35 | The organizer may undo the latest bid before closing a player |
| C-36 | One live match per scorer login, on one device |
| C-37 | The organizer may score; organizer-entered balls are labelled |
| C-38 – C-43 | Auction settings lock at auction start; credential resets; Dot control; top-ups only between players; running between wickets; price groups assigned until auction start |
| C-44 | Play stops on the field while a live correction awaits the organizer |

Main wording fixes: "one player short" now applies only when fewer players than the playing side are available; withdrawn players no longer count toward the pool cap, so post-auction replacements can be approved; Round 2 automatic allocation covers a single leftover player; bid feasibility counts each player at their own price and can be blocked by another team's situation.

## Open decisions before approval

| ID | Question |
|----|----------|
| O-12 | A team playing one short can't cover the bowling pattern (7 players, 8 fresh-bowler overs). Allow one player an extra over, treat it as a walkover, or something else? |
| O-13 | A correction shows an innings should have ended earlier, or makes a later bowler illegal. Void the later balls with organizer approval? |
| O-14 | A correction reopens innings 1 after innings 2 has started. What happens to innings 2 balls? |
| O-15 | With one scorer login and one live match, the organizer must score a second court. Acceptable? |
| P-15 | Add a match scoreboard to the Big screen? |
| P-16 | Can viewers download the squads PDF and share cards? |
| P-17 | Photo required or optional (organizer setting, default optional)? |
| P-18 | Leaderboard tie order and length |
| P-19 | MVP formula (1 per run, 12 per wicket, 1 per dot ball) |
| P-20 | What "how much needed" shows in the qualification outlook |
| P-21 | Outlook for league-only and knockout-only tournaments |

## How to approve

Reply with one of:

1. **Approve** – requirements are frozen as version 1.1 (with the open items resolved or deferred), and Phase 2 (architecture and UX) begins.
2. **Approve with changes** – list the changes; every affected rule, example and criterion is updated, then approval is requested again.
3. **Not yet** – name the area needing more discussion.

Accepting the package also accepts the recommendations for any P-15 to P-21 items not yet answered, and the remaining proposed assumptions in PRD §7 (A-01 to A-03, A-05 to A-10, A-12, A-15, A-16) unless you change them.

## Change control

After approval, any rule change gets a new decision-log entry, and the old rule is marked Superseded. Every affected business rule, workflow, edge case and acceptance criterion is updated in the same change.

## Updates since version 1.2

See [../decision-log.md](../decision-log.md) for all decisions recorded after approval (`C-50` through `C-75`), including:

- **C-51 & C-75:** Invite-only organizer accounts, strict platform admin vs organizer role separation, one-time 24-hour setup/reset URLs (`/set-password?token=...`), and the organizer forgot-password request queue (`/forgot-password` → `/admin`).
- **C-69 – C-72:** Closed `O-12` through `O-15` (short-handed bowling pattern, correction voiding/reopening, single live match per scorer login).
