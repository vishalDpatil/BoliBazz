# BoliBazz – Business Rules

Version: 1.2 draft for requirements approval (adds §17–§20 and BR-REG-06 to 08) · Date: 2026-12-12
Each rule has an ID (BR-AREA-nn) and a source: **Brief §n** (project instructions section), **C-nn** (decision log) or **A-nn** (PRD assumption). Every configurable value is marked *(config)*, with its default.

**Status:** a rule is **Confirmed** unless it is marked **(Proposed – A-nn)**, meaning it rests on an assumption accepted with the package, or **(Open – O-nn)**, meaning it waits for a decision.

Example used throughout: **6 teams × 8 players = 48 places**, 5 overs per side.

---

## 1. Access and isolation (ACC)

| ID | Rule | Source |
|----|------|--------|
| BR-ACC-01 | Each tournament has exactly one owner. An organizer may own many tournaments at once, edits one at a time, and can switch between them. | Brief §2, C-01 |
| BR-ACC-02 | All tournament data (players, teams, rules, access credentials, bids, scores, payments) belongs to exactly one tournament. No query, screen, live update or export may show one tournament's data in another. | Brief §2, C-01 |
| BR-ACC-03 | Each tournament has one scorer login, created by the organizer, valid for that tournament only. The scorer can score any fixture in that tournament, propose corrections and submit scorecards, but can't change setup, money or auction data, and can't approve corrections or results. | Brief §2, C-02, C-33 |
| BR-ACC-03a | The scorer login can have only one match in progress at a time, on one device. Starting a second match, or scoring the same match from a second device, is blocked with the reason. | C-36 |
| BR-ACC-03b | The organizer may also record the toss and score a match. Organizer-entered balls are labelled; corrections to them use the same proposal-and-approval record. | C-37 |
| BR-ACC-04 | The registration URL only allows submitting an application. The viewer code only allows read-only access. They're separate, and neither grants the other's access. | Brief §2 |
| BR-ACC-05 | Contact details, pending registrations, registration fees, refunds and top-up cash records are private to the organizer. | Brief §2, C-30 |
| BR-ACC-06 | The organizer can regenerate the viewer code and reset or disable the scorer login; old credentials stop working immediately. | C-39 |
| BR-ACC-07 | Viewers can see live bids, virtual purses, sales, squads, fixtures, live scorecards, ball history, results, standings, the bracket, leaderboards, the qualification outlook and the Big screen display. | Brief §2, C-45, C-48, C-49 |
| BR-ACC-08 | The platform admin role is governance-only (`ROLE_ADMIN`, not `ROLE_ORGANIZER`). Admins manage organizer accounts, password reset requests, and platform-level tournament visibility/deletion, and cannot create or run tournaments or templates (HTTP 403). | C-51, C-75 |
| BR-ACC-09 | Creating an organizer account or resetting an organizer's password issues a one-time, 24-hour shareable URL (`/set-password?token=...`). Tokens are stored SHA-256 hashed, work once, and issuing a new link invalidates any prior unused link. Resetting ends all open sessions immediately. | C-51, C-75 |
| BR-ACC-10 | Organizers who forget their password can submit a rate-limited request on `/forgot-password` with a generic confirmation message (no username enumeration). Pending requests appear on `/admin` for the admin to issue a reset link or dismiss. Signed-in admins and organizers can change their own password anytime via `/change-password`. | C-75 |

## 2. Tournament setup and reuse (SET)

| ID | Rule | Source |
|----|------|--------|
| BR-SET-01 | Format *(config)*: league, knockout, or league plus playoffs. | Brief §3 |
| BR-SET-02 | Team count *(config, default 6)* and exact squad size *(config, default 8)*; team names and logos. | Brief §3 |
| BR-SET-03 | Starting virtual purse *(config)*; per-team minimum and maximum for Batsman, Bowler and All-rounder *(config)*. Equal minimum and maximum mean an exact requirement. The role limits must be able to add up to the squad size (sum of minimums ≤ squad size ≤ sum of maximums), or setup is blocked with the reason. | Brief §3 |
| BR-SET-04 | Tournament-wide base price, optional price groups with their own price, and minimum bid increment *(config)*. | Brief §3, §5 |
| BR-SET-05 | Top-up terms *(config)*: cash fee per activation, virtual points per team per activation, maximum activations (0 disables). | Brief §7 |
| BR-SET-06 | Match settings *(config)*: playing-side size (default = squad size), overs per side, bowling pattern (fresh bowler every over, or a custom pattern such as 2–1–1), last-batter rule (default: innings closes with one batter left), solo-batter run counting (all completed runs or pairs-only), free hit on/off, tie policy. | Brief §3, §8 |
| BR-SET-07 | League settings *(config)*: points (default Win 2, Tie 1, No result 1, Loss 0), tie-breaker order (default Points → Wins → NRR → Head-to-head → recorded draw), round-robin type (default single), playoff format (default Top-4 semi-finals). | C-10, C-12, C-15, C-22 |
| BR-SET-08 | Registration fee and default refund policy *(config)*, shown on the registration form. | C-30 |
| BR-SET-09 | Every setup change shows its impact immediately. Example: changing teams from 6 to 8 with squads of 8 changes the required pool from 48 to 64 and the single round-robin from 15 to 28 matches. | Brief §3, C-21, C-22 |
| BR-SET-10 | Settings can be reused from another tournament. Player applications, photos, payments, refunds, sales, scores and access credentials are never copied. | Brief §3, C-47 |
| BR-SET-11a | Lock points for competition settings: format, team count, round-robin type, playoff format and all pairings lock when the auction starts. Points values and the tie-breaker order lock at the first Official league result. | C-10, C-12, C-31 |
| BR-SET-11b | Lock points for auction settings: squad size, role limits, purse, base and group prices, increment and top-up terms lock when the auction starts. | C-38, Brief §7 |
| BR-SET-11c | Every locked field explains why it's locked. | Brief §11 |

## 3. Registration and cash payment (REG)

| ID | Rule | Source |
|----|------|--------|
| BR-REG-01 | Players self-register through the tournament registration URL, or a helper submits the same form for them. | Brief §4 |
| BR-REG-02 | Each applicant declares a primary skill (batting or bowling) and may declare the other as secondary. | Brief §4 |
| BR-REG-03 | Submission, cash payment verification and approval are separate recorded events. Payment must be verified before approval. | Brief §4, C-67 |
| BR-REG-04 | Payment verification is idempotent: confirming the same payment twice records it once. | Brief §11 |
| BR-REG-05 | The owner can edit any application and keeps approval authority, whoever submitted it. | Brief §2 |
| BR-REG-06 | The registration form has a photo upload (camera or gallery), available to the player or a helper. **(Proposed – P-17)** Required or optional is an organizer setting, default optional; JPEG, PNG or WebP up to 5 MB, cropped square and resized automatically; players without a photo show their initials. | C-47, P-17 |
| BR-REG-07 | A photo is private to the organizer while the application is pending, rejected or released. It's shown to viewers only after approval. The form states this before submission. | C-47 |
| BR-REG-08 | The organizer can replace or remove any player's photo; the change is recorded. | C-47, BR-GEN-03 |

## 4. Approval and role assignment (APP)

| ID | Rule | Source |
|----|------|--------|
| BR-APP-01 | The organizer assigns exactly one auction role at approval. Batting only → Batsman. Bowling only → Bowler. Both skills (either order) → Batsman, Bowler or All-rounder. | Brief §4 |
| BR-APP-02 | Required approved pool = teams × squad size. The auction can't start below it; approvals above it are blocked; further applications may stay pending. (47 → can't start; 48 → headcount met; 49th → blocked.) | Brief §4, C-03 |
| BR-APP-03 | An approval or role change is blocked if it makes the pool impossible to complete: a role count above teams × role maximum, or too few remaining places to reach teams × role minimum for any role. The message states the reason, and the application stays pending. For dual-skill players, a role that works is suggested. | C-26 |
| BR-APP-04 | The approval screen always shows declared skills, approved count by role, remaining places by role, and warnings as limits get close. | Brief §4, C-26 |
| BR-APP-05 | Roles can be changed until the auction starts. Full feasibility (headcount, role limits, purses against base prices) is rechecked at auction start. | C-26 |
| BR-APP-06 | Each player appears in exactly one auction set (by role) and occupies one squad place. | Brief §4 |
| BR-APP-07 | Withdrawn and released players don't count toward the approved pool. The pool cap (BR-APP-02) counts active approved players only. | C-27, C-28 |
| BR-APP-08 | The organizer may assign an approved player to an optional price group at or after approval, until the auction starts. Players without a group use the default base price. | C-43 |

## 5. Withdrawals, replacements and short-handed play (WDR)

| ID | Rule | Source |
|----|------|--------|
| BR-WDR-01 | Before the auction, the organizer can mark an approved player Withdrawn with a reason. The record is kept. The place reopens, the auction can't start until the pool is full again, and the organizer approves a replacement from pending paid applicants under BR-APP-03. There's no automatic promotion. | C-27 |
| BR-WDR-02 | A sold player can be marked Withdrawn only after the auction ends. | C-28 |
| BR-WDR-03 | Post-auction replacement: the organizer chooses a pending paid applicant whose declared skills allow a role that keeps the team within its role limits, approves them with that role (BR-APP-01; the withdrawn player no longer counts toward the pool, BR-APP-07) and assigns them directly to the team at the default base price, with no re-auction. The purse history records the withdrawn player's price as refunded and the base price as charged. | C-28 |
| BR-WDR-04 | The withdrawn player's past match statistics stay. The replacement is eligible from the next fixture whose lineup isn't locked. | C-28 |
| BR-WDR-05 | Without a replacement, the team continues with a reduced squad. The exact squad size applies to the auction result and to replacements. A team must field the full playing side whenever it has enough available players; it may field playing side − 1 only when fewer players than the playing side are available. The opponent keeps its full side. Example: squads of 8, six-a-side; one unreplaced withdrawal leaves 7, so the team still fields 6. | C-28, C-29 |
| BR-WDR-06 | A short-handed team's innings still closes when one batter remains (so it has one fewer wicket), unless "last batter plays alone" applies. No player may bat twice. Any lineup player may bowl (BR-MAT-02), and the lineup check revalidates the bowling pattern. If the available players still can't cover the pattern, BR-MAT-05a applies instead of rejecting the lineup. | C-29, C-69 |
| BR-WDR-07 | A team that can't field playing side − 1 can't play; the organizer records a walkover (BR-INT-05). | C-29, C-19 |

## 6. Fees and refunds (FEE)

| ID | Rule | Source |
|----|------|--------|
| BR-FEE-01 | Default refund policy *(config)*: full refund for withdrawal before the auction; no refund after the auction starts; full refund for paid applicants never approved, when the organizer releases them from the replacement list. | C-30 |
| BR-FEE-02 | The organizer can record a different refund amount with a reason. | C-30 |
| BR-FEE-03 | Refunds are cash-out entries, kept separate from registration fees and top-up payments, private to the organizer, and recorded only once per request (no duplicates from repeated taps). | C-30, Brief §7 |

## 7. Auction pricing and bidding (AUC)

| ID | Rule | Source |
|----|------|--------|
| BR-AUC-01 | The auction uses virtual points. The organizer enters every bid manually. | Brief §5 |
| BR-AUC-02 | The approved role decides the player's auction set. The price group (or the default) decides their opening price and automatic-sale price. A group price overrides the default. | Brief §5 |
| BR-AUC-03 | The opening bid must be at least the applicable base price. Each later bid must be at least the current highest bid plus the minimum increment. | Brief §5 |
| BR-AUC-04 | A bid must fit the bidding team's purse, remaining squad places, role limits, and the base-price category cap: each team may hold at most one active player from each `(role, base price)` combination. At auction start, any `(role, base price)` bucket with more players than teams is rejected with a clear error. | Brief §5, C-78 |
| BR-AUC-05 | A bid is blocked if accepting it would make it impossible to place every remaining player (across all remaining sets, including pending Round 2 players) within all teams' purses, exact squad sizes and role minimums and maximums. Each remaining player is counted at their own applicable price (group or default). The block names the specific team, player or set, for example "Kings would have 900 points left but need 2 more players at 500 minimum each" or "Karan (Gold, 800) could then go to no team". | Brief §5, C-43 |
| BR-AUC-06 | A team may spend its whole purse if the resulting allocation is still feasible. | Brief §5 (supersedes warning-only rule, S-02) |
| BR-AUC-07 | When the organizer closes bidding on a player, the highest valid bidder wins. A player can be sold only once; a repeated or concurrent close or sale is rejected. | Brief §5, §11 |
| BR-AUC-08 | A bid entered against an out-of-date view (for example after another session recorded a higher bid) is rejected with the current state shown. | Brief §11 |
| BR-AUC-09 | Every bid, undo, block, sale, automatic sale, random draw and top-up is recorded in the auction history. | Brief §6 |
| BR-AUC-10 | Before closing a player, the organizer may undo the latest bid on that player. The previous highest bid becomes current again, the undo is recorded and shown live to viewers. Only the latest bid can be undone, and nothing can be undone after the player is closed. | C-35 |

## 8. Auction rounds and automatic sales (RND)

| ID | Rule | Source |
|----|------|--------|
| BR-RND-01 | Round 1: a role set is drawn at random from the remaining sets; players are drawn at random within the active set; the set is finished before the next opens. | Brief §6 |
| BR-RND-02 | Round 1 players with a valid bid are sold to the highest bidder; players with no bid carry into Round 2. | Brief §6 |
| BR-RND-03 | Round 2 is final. Only sets containing unsold players reopen. Each remaining player gets one bidding opportunity. A player with no bid stays pending and the next player is offered. | Brief §6 |
| BR-RND-04 | If, after a sale, only one team can validly take a pending player, that player is automatically assigned to that team. | Brief §6 |
| BR-RND-05 | If one or more players remain after their Round 2 opportunities, the system randomly chooses a valid allocation among eligible teams (with a single player and a single eligible team, that team). The draw is recorded in the auction history. | Brief §6 |
| BR-RND-06 | Each automatic assignment charges the receiving team the player's applicable base price and is recorded as an automatic sale. | Brief §6 |
| BR-RND-07 | An automatic assignment that would use a place needed for a player in a later set is rejected. | Brief §6 |
| BR-RND-08 | The auction finishes only when every approved player is assigned exactly once, every squad is full, all role limits are met and no purse is negative. Reference: three sets of 16; Round 1 sells 14, 16 and 14; Round 2 reopens only sets 1 and 3; final result 48 sales in six squads of eight. Because every accepted bid and automatic sale keeps a valid completion possible (BR-AUC-05, BR-RND-07), Round 2 can always finish. A worked example is AC-RND-08. | Brief §6 |

## 9. Paid purse top-ups (TOP)

| ID | Rule | Source |
|----|------|--------|
| BR-TOP-01 | Top-up terms are fixed before the auction and don't change during it. A maximum of 0 disables top-ups. | Brief §7 |
| BR-TOP-02 | A top-up activation is per-team: the organizer activates it for one named team, and only that team's purse rises by the fixed points amount, exactly once. A repeated tap or retried request never creates a second credit, and no other team is affected by that activation. | C-68 (supersedes "equal credit to every team", S-06) |
| BR-TOP-03 | The activation limit counts across both rounds combined, for the tournament as a whole (not per team); once reached, no team may activate further. | Brief §7, C-68 |
| BR-TOP-04 | Top-up cash records are kept separate from registration fees and refunds, and record which team the activation was for and paid by. | Brief §7, C-68 |
| BR-TOP-05 | After a top-up, any previously blocked bid can be re-entered and is revalidated. Top-ups change purses only; squad and role rules still apply. | Brief §7 |
| BR-TOP-06 | Top-ups can be activated only between players, in either round, not while a player's bidding is open. | C-41 |

## 10. Fixtures (FIX)

| ID | Rule | Source |
|----|------|--------|
| BR-FIX-01 | Fixtures are generated by the system only; the organizer can't add, delete or re-pair them. The organizer sets date, time and court until each fixture's toss. | C-21, C-31 |
| BR-FIX-02 | League stage: standard round-robin (circle method), single *(default)* or double *(config)*. 6 teams single = 15 matches in 5 rounds, each team once per round; double = 30. | C-21, C-22 |
| BR-FIX-03 | League plus playoffs: playoff format *(config)* Top-4 semi-finals (1v4, 2v3, final; default), IPL-style (Q1 1v2, Eliminator 3v4, Q2 Q1-loser v Eliminator-winner, final) or Top-2 final (1v2). Top-4 and IPL need at least 4 teams; Top-2 needs at least 3. | C-15 |
| BR-FIX-04 | Playoff fixtures are filled only after every league result is Official; until then they show placeholders such as "1st place v 4th place". | C-15, C-21 |
| BR-FIX-05 | Knockout-only: a recorded random draw at setup fixes the whole bracket. In each round, if the number of teams left is odd, exactly one team gets a bye; otherwise everyone plays. Total matches = teams − 1. No team gets a second bye if another arrangement avoids it. The full route is visible to viewers. | C-23, C-24 |
| BR-FIX-06 | Later-round slots show placeholders ("Winner SF1") until filled by Official results. | C-21 |
| BR-FIX-07 | Pairings are generated at setup, regenerated if the team count or format changes during setup (with the impact shown), and lock when the auction starts. | C-21, C-31 |

## 11. Lineups and match rules (MAT)

| ID | Rule | Source |
|----|------|--------|
| BR-MAT-01 | By default the full squad plays. If the playing side is smaller (for example six-a-side from squads of 8), the organizer selects that many players per team before the fixture. | Brief §8 |
| BR-MAT-02 | Any player in the match lineup may bowl, including a player auctioned as a Batsman. | Brief §8 |
| BR-MAT-03 | Fresh bowler every over: each bowler bowls at most one over per innings. Custom pattern (for example 2–1–1 for 4 overs): one bowler may bowl up to 2 overs and two others up to 1 each. | Brief §8 |
| BR-MAT-04 | No bowler bowls consecutive overs (Ravi → Aman → Ravi → Dev is valid; Ravi → Ravi is blocked). | Brief §8 |
| BR-MAT-05 | A lineup is rejected if it can't complete the bowling pattern (6 players can't deliver 8 fresh-bowler overs). | Brief §8 |
| BR-MAT-05a | Exception for a short-handed team (BR-WDR-06): if the shortfall is covered by one bowler taking one extra, non-consecutive over, the lineup is accepted instead of rejected. The short-handed team picks who bowls the extra over; the batting side's organizer/captain must confirm a repeat bowler will be used before that over, or it's a walkover (BR-WDR-07). No bonus runs or other penalty apply to the over. | C-69 |
| BR-MAT-06 | Before the toss, the organizer may reduce the overs equally for both sides. | C-18 |
| BR-MAT-07 | **(Proposed – A-05)** The toss winner and decision are recorded by the scorer or organizer before the first ball. | A-05 |
| BR-MAT-08 | An innings ends when the overs are complete, the target is reached, or only one batter remains (default). With "last batter plays alone" on, it ends when every batter is out. | Brief §8 |
| BR-MAT-09 | A solo last batter always stays on strike. Run counting *(config)*: every physically completed run, or pairs-only (1 completed run scores 0, 2 score 2, 3 score 2). Pairs-only applies only to physically completed runs, including on wides and no-balls; 1D, 2D and penalties always count in full. | Brief §8, C-25 |
| BR-MAT-10 | Tie policy *(config)*: default = tied league match gives 1 point each with no Super Over, and a tied knockout or playoff match goes to a Super Over. Alternative = Super Over for every tied match. | Brief §8, C-07 |

## 12. Live scoring (SCO)

| ID | Rule | Source |
|----|------|--------|
| BR-SCO-01 | The scorer selects the striker, the non-striker (where applicable) and the bowler, then records each delivery: runs, extras, wicket and dismissed player. Controls: 1D, 2D, Dot, Box Out, No-ball, Wide, Wicket. There's no 6 button. | Brief §9, C-40 |
| BR-SCO-02 | 1D / 2D: award 1 or 2 runs; the award itself causes no strike change; a legal delivery counts as 1 ball. Dot: a legal delivery with no runs and no wicket. | Brief §9, C-40 |
| BR-SCO-02a | Running: on a legal delivery or a no-ball that doesn't reach a 1D/2D zone, batters may run. Completed runs go to the batter (on a no-ball, in addition to the 1-run penalty), and odd completed runs change ends. A solo last batter follows BR-MAT-09. | C-42, C-25 |
| BR-SCO-03 | Box Out on an ordinary legal ball (a direct hit outside the box before bouncing): striker out, 0 runs, 1 legal ball, wicket credited to the bowler. | Brief §9 |
| BR-SCO-04 | No-ball: 1 penalty run, 0 legal balls; only a run-out can dismiss a batter; a direct hit outside the box leaves the striker in. | Brief §9 |
| BR-SCO-05 | No-ball + 1D = 2 team runs; No-ball + 2D = 3. The award causes no strike change. | Brief §9 |
| BR-SCO-06 | Free hit *(config on/off)*: a no-ball creates a free hit; a wide or another no-ball carries it to the next legal delivery; at most one free hit is pending. | Brief §9 |
| BR-SCO-07 | Direct hit outside the box on a legal free hit: 0 runs, 1 legal ball, striker stays in, no wicket, free hit used up. | Brief §9 |
| BR-SCO-08 | Wide: 1 penalty run, 0 legal balls. If the keeper misses it, batters may run; completed runs are added as wide extras; odd completed runs change ends. 1D and 2D are disabled on a wide. | Brief §9 |
| BR-SCO-09 | Wide + stumped (ordinary wide): striker out, wide penalty counted, wicket credited to the bowler. | Brief §9 |
| BR-SCO-10 | Wide + run-out: wide penalty plus runs completed before the wicket; the selected batter is out; no bowler credit. | Brief §9 |
| BR-SCO-11 | Wide on a free hit: run-out is the only dismissal allowed; the free hit carries forward. | Brief §9 |
| BR-SCO-12 | Ends change at the end of every over (standard Laws). | C-14 |
| BR-SCO-13 | Each delivery is saved exactly once; a retried submission never records a ball twice (assumption A-06). | Brief §11 |
| BR-SCO-13a | The scoring UI keeps a small client-side FIFO retry queue in `localStorage` (`offlineBallQueue.ts`) for unsent deliveries while offline, using each delivery's `Idempotency-Key` and chained `If-Match` version. While any delivery is queued, the UI clearly shows "not saved yet" and pauses further ball entries until synchronization completes; discarding the queue shows the unsaved count and requires explicit confirmation. Failed synchronization preserves queued deliveries. There is no full offline database or multi-device sync engine; A-06 (scorer normally has a working connection) stands. | C-73 |
| BR-SCO-14 | Acceptance example: from 32/2 after 3.4 overs, a wide with 1 completed run and a run-out attempting the second gives 34/3 after 3.4 overs. | Brief §9 |
| BR-SCO-15 | Each ball is submitted against the match's current ball number. A submission from an out-of-date screen (for example a second device) is rejected and the screen refreshes. | Brief §11, C-36 |
| BR-SCO-16 | After a wicket, the scorer selects the incoming batter and who is on strike for the next ball. | C-14 |
| BR-SCO-17 | **(Proposed – A-16)** Player figures follow standard practice: all wide runs and no-ball penalties are charged to the bowler; a wide isn't a ball faced; a no-ball is a ball faced; run-outs aren't credited to the bowler. | C-14, A-16 |
| BR-SCO-18 | A legal catch dismisses the striker for zero delivery runs and credits the bowler. Record one catch for the selected fielding player, including when the bowler catches it. A stumping credits the selected keeper, who cannot be the bowler. Only the fielding lineup is eligible. Voided deliveries give no fielding credit. Historical dismissals without a recorded fielder remain unattributed. | BoliBuzz 2.0 §21 |

## 13. Super Overs (SO)

| ID | Rule | Source |
|----|------|--------|
| BR-SO-01 | Each side bats 1 over; each team nominates 3 batters and 1 bowler from its match lineup (entered by the scorer, **Proposed – A-15**); 2 wickets end the innings; the team that batted second in the match bats first. | C-17, A-15 |
| BR-SO-02 | Match box-cricket scoring applies (1D, 2D, Box Out, wides, no-balls, free hit if on). "Last batter plays alone" doesn't apply. A free hit pending at the end of the match doesn't carry over. | C-17 |
| BR-SO-03 | If a Super Over is tied, further Super Overs are played until there's a winner. A bowler from a previous Super Over can't bowl the next; a batter dismissed in any previous Super Over can't bat again. | C-16 |
| BR-SO-04 | If the organizer records that play can't continue: a playoff goes to the higher league seed; a knockout-only match goes to a recorded random draw; a league match (under "Super Over for every tie") stays tied, 1 point each. | C-16 |
| BR-SO-05 | A league match decided by Super Over: winner W (SO) with win points, loser L (SO) with 0. The tie column isn't used. | C-11 |

## 14. Interruptions and walkovers (INT)

| ID | Rule | Source |
|----|------|--------|
| BR-INT-01 | No target revision in the MVP (DLS is future scope). | C-18 |
| BR-INT-02 | The organizer can suspend a live match; it resumes later from the same ball with the same batters, bowler and any pending free hit. Viewers see "Suspended" with the reason. | C-18 |
| BR-INT-03 | The organizer can abandon a match = No result. League: 1 point each, excluded from NRR. Playoff: higher league seed advances. Knockout-only: recorded random draw. Recording the abandonment is the organizer's approval; the result is Official immediately. | C-18, C-09 |
| BR-INT-04 | **(Proposed – A-16)** Individual statistics from deliveries actually bowled in an abandoned match stay in player figures (standard practice). | C-14, A-16 |
| BR-INT-05 | Walkover, recorded only before the toss, with a reason: the team present gets W (WO) and win points; the absent team L (WO) and 0; excluded from NRR and player statistics; in a playoff the team present advances. Recording the walkover is the organizer's approval; the result is Official immediately. | C-19, C-09 |
| BR-INT-06 | Both teams absent: league = "Abandoned – both absent", 0 points each, excluded from NRR (**Proposed – A-16**: counts as Played for both); playoff = organizer reschedules. | C-19, A-16 |

## 15. Corrections and official results (COR)

| ID | Rule | Source |
|----|------|--------|
| BR-COR-01 | The scorer may propose a correction to any delivery (including Super Over deliveries) during a live match, between innings, after submitting the scorecard, or after the result is Official. A proposal gives the original entry (filled in by the app), the proposed change and a reason, and has no effect until the organizer approves it. | Brief §10, C-33 |
| BR-COR-02 | In a live match, an open correction request stops play on the field and blocks new ball entries for that match only, until the organizer decides. The organizer is alerted. Viewers keep seeing the current scorecard, marked "Correction under review". Other fixtures carry on. | Brief §10, C-44 |
| BR-COR-03 | The organizer approves (affected scores, figures, free-hit states and results are recalculated) or rejects (the original stays). Recalculation keeps the batters and bowlers recorded on later balls. The request and decision are recorded, and play and scoring resume if the match is still live. | Brief §10 |
| BR-COR-03a | If an approved correction shows an innings ended by mistake (for example a typo recorded a final wicket, or one ball was still due), the innings is restored and the remaining balls are played. | C-32 |
| BR-COR-03b | If an approved correction shows an innings should have ended earlier (target already reached, or the last wicket fell sooner), or makes a later over's recorded bowler illegal, every ball recorded after that point is voided. Voiding requires explicit organizer approval before the correction is applied; if declined, the correction is not applied. | C-70 |
| BR-COR-03c | Restoring innings 1 (BR-COR-03a) after innings 2 has started: innings 2's already-recorded balls are kept, not discarded, but innings 2 is suspended (no further scoring accepted) until innings 1 is completed and closed again; scoring then resumes in innings 2 from where it left off. | C-71 |
| BR-COR-04 | After corrections are resolved, the scorer submits the final scorecard; viewers see "Awaiting organizer confirmation". | Brief §10 |
| BR-COR-04a | While a result is awaiting confirmation, the organizer may return it to the scorer with a reason. Viewers see "Returned for correction". The scorer proposes corrections (BR-COR-01) and resubmits. | C-34 |
| BR-COR-05 | Only organizer approval makes a result Official. Standings, NRR and progression update only then. | Brief §10, C-09 |
| BR-COR-06 | An Official result is reopened, with a reason, to fix a scoring error, either directly by the organizer or when the organizer approves a scorer's proposal (BR-COR-01). Viewers see "Under correction"; the table keeps the previous Official values until re-approval; on re-approval scores, figures, points and NRR are recalculated. | C-20, C-33 |
| BR-COR-07 | Bracket protection: if no affected downstream fixture has started, qualification, seeding and playoff fixtures are regenerated. Once one has started, the table and statistics are corrected but qualification, seeding and advancement stand, with the note "Qualification fixed when playoffs began". A playoff result's winner can change only until the next-round fixture it feeds has started. | C-20 |
| BR-COR-08 | Viewers can't propose or approve anything. The scorer can propose but never approve a correction, approve a result or reopen a result without organizer approval. | C-20, C-33 |

## 16. Standings and net run rate (STD)

| ID | Rule | Source |
|----|------|--------|
| BR-STD-01 | Columns: Played, Won, Lost, Tied, No result, Points, NRR. Super Over and walkover results are flagged (SO) and (WO). | C-10, C-11, C-19 |
| BR-STD-02 | Points *(config)*: Win 2, Tie 1 each, No result 1 each, Loss 0. | C-10 |
| BR-STD-03 | Ranking: Points, then the configured order of Wins, NRR and Head-to-head, then a recorded random draw. When three or more teams are level, each criterion is applied among only those teams. In a double round-robin, head-to-head combines both meetings; 1–1 moves to the next criterion. | C-12, C-22 |
| BR-STD-04 | NRR = (runs scored ÷ overs faced) − (runs conceded ÷ overs bowled), with overs from balls (3.2 overs = 20 balls = 3.333). An innings that ends early because only one batter is left counts as the full quota (or the reduced quota). A successful chase uses balls actually faced. Super Overs, no-results and walkovers are excluded. | C-13, C-18, C-19 |
| BR-STD-05 | Each standings row can show the per-match runs and overs used in the NRR. | C-13 |
| BR-STD-06 | Teams level on every criterion are shown as level until the organizer records a random draw, which is kept in the audit history. | C-12 |

## 17. Big-screen display (DSP)

| ID | Rule | Source |
|----|------|--------|
| BR-DSP-01 | The viewer portal has a read-only Big screen layout for a TV or projector, opened with the viewer code. It has no controls and shows no private data. | C-45 |
| BR-DSP-02 | During the auction it shows: the player on the block (photo, name, role, set, price group, opening price); the current highest bid and leading team, or "Opening at <price>"; the last few bids; every team's remaining purse, filled places and role counts against limits; round and set progress. | C-45 |
| BR-DSP-03 | It shows banners for Sold, Unsold (carried to Round 2), Automatic sale, Bid undone and Top-up activated, within the live-update target. | C-45, BR-AUC-09/10 |
| BR-DSP-04 | Between players it shows the next set drawn and the auction summary; after the auction it cycles through each team's final squad. | C-45 |
| BR-DSP-05 | **(Proposed – P-15)** A match scoreboard mode: score, overs, current batters and bowler, last 6 balls, target and runs needed, free-hit indicator. | P-15 |

## 18. Exports and share cards (EXP)

| ID | Rule | Source |
|----|------|--------|
| BR-EXP-01 | Team-wise squads PDF: per team, the name and logo; each player's photo, name, role, price and how acquired (bid, automatic sale or replacement); purse spent and left. | C-46 |
| BR-EXP-02 | Excel workbook: team-wise squads, the full sale log (round, price, bid or automatic), Round 1 unsold players, and purse history (start, top-ups, spent, remaining). Organizer only. | C-46 |
| BR-EXP-03 | A sold-player share card image (photo, name, role, team and logo, price, "Automatic sale" where it applies) is available as soon as the player is sold. A team squad card image is available per team. | C-46 |
| BR-EXP-04 | Exports and cards never contain contact details, fees, refunds, pending applications or top-up cash records. | C-46, BR-ACC-05 |
| BR-EXP-05 | Every export shows "As of <date and time>" and reflects post-auction replacements and withdrawals at that moment. | C-46, BR-WDR-03 |
| BR-EXP-06 | **(Proposed – P-16)** Viewers can download the squads PDF, share cards and team cards; the Excel workbook stays organizer-only. | P-16 |

## 19. Leaderboards (LDR)

| ID | Rule | Source |
|----|------|--------|
| BR-LDR-01 | Three tournament leaderboards: Most runs, Most wickets (wickets credited to the bowler, including Box Out and stumpings on wides) and MVP. | C-48 |
| BR-LDR-02 | They update every time a match result becomes Official, and are recalculated when a reopened result is re-approved. Results awaiting confirmation, returned or under correction don't change them. | C-48, C-09, C-20 |
| BR-LDR-03 | They include league, playoff and knockout matches. Super Over deliveries and walkovers are excluded; deliveries actually bowled in an abandoned match count. | C-48, A-16 |
| BR-LDR-04 | **(Proposed – P-18)** Most runs ties: higher strike rate, then fewer balls faced. Most wickets ties: lower economy, then fewer runs conceded. Equal MVP points share a rank. Top 5 shown, full list on tap; each row opens match-by-match figures. | P-18 |
| BR-LDR-06 | The additional fielding table orders players by catches plus stumpings from the same official results. Caught and bowled contributes once. It does not affect MVP. | BoliBuzz 2.0 §21 |
| BR-LDR-05 | **(Proposed – P-19)** MVP points *(config, locked at the first Official result)*: 1 per run scored, 12 per wicket credited to the bowler, 1 per dot ball bowled; fielding not counted. Each Official scorecard shows that match's top MVP scorer as "Top performer". | P-19 |

## 20. Qualification outlook (QUA)

| ID | Rule | Source |
|----|------|--------|
| BR-QUA-01 | In a round-robin league stage, the outlook appears once at least the configured share *(config, default 50%)* of league matches are Official. 6 teams single round-robin (15 matches): from the 8th Official result; double (30): from the 15th. | C-49 |
| BR-QUA-02 | The cut-off is the number of playoff places: 4 for Top-4 semi-finals and IPL-style, 2 for Top-2 final. | C-49, C-15 |
| BR-QUA-03 | Each team shows one status. **Qualified**: finishes inside the cut-off under every possible outcome of the remaining matches. **Eliminated**: finishes outside it under every outcome. **In contention**: otherwise. | C-49 |
| BR-QUA-04 | For a team in contention, the outlook shows its remaining matches, maximum possible points, the wins it needs to qualify regardless of other results (if any), any other results it depends on, and "May come down to NRR" when its qualifying scenarios include a points tie at the cut-off. Ties and no-results (1 point each) count as possible outcomes. | C-49, C-10 |
| BR-QUA-05 | A tie on every criterion that would need the organizer's random draw (BR-STD-06) is shown as "May need a draw", never as qualified or eliminated. | C-49, C-12 |
| BR-QUA-06 | The outlook uses Official results only and is recalculated after every Official result and every re-approved correction. | C-49, C-09 |
| BR-QUA-07 | **(Proposed – P-20)** For a team in contention whose outcome may depend on NRR, the outlook also shows the NRR margin needed in its next match, for example "Bat first and score 50: win by at least 14 runs. Chase 50: win within 3.4 overs." | P-20 |
| BR-QUA-08 | **(Proposed – P-21)** League-only tournaments show title chances with the same rules ("Champions", "Can still finish 1st", "Can't finish 1st"). Knockout-only tournaments don't show an outlook; the bracket shows each team's route. | P-21 |

## 21. Guiding principle (GEN)

| ID | Rule | Source |
|----|------|--------|
| BR-GEN-01 | Where a cricket rule isn't defined here, follow ICC playing conditions, the MCC Laws of Cricket or common IPL practice, except where a confirmed box-cricket rule or owner decision says otherwise. | C-14 |
| BR-GEN-02 | Every blocked action explains why and shows the next valid step. | Brief §11 |
| BR-GEN-03 | Every financial, auction, scoring and result action records the actor, time, and before and after values. | Brief §10, §11 |

## Captain allocation

BR-DRAW-01. Before auction, each team can have one captain. The organizer can record physical slips or run a digital draw. Choose one unique owner name and one distinct approved, unassigned captain per available team. Owners can also be captains. Each selection removes one slip from its bowl. The final remaining trio goes directly to review. Closing an unfinished draw preserves saved assignments.

BR-DRAW-02. Captains count in the approved player pool, squad size and approved role limits. Charge each team the default base price once per captain. Exclude captains from auction lots.

BR-DRAW-03. Issuing a digital draw invitation authorizes its recipient to draw one slip for the currently selected owner. The invitation expires after five minutes or when the draw advances. It cannot approve the allocation or expose the remaining bowls.
