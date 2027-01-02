# BoliBazz Decision Log

Phase: 1 – Requirements **approved by the owner on 2026-12-12** (package v1.2, requirements and MVP acceptance criteria). Per the approval terms in `requirements/00-README.md`, unanswered proposals P-15 to P-21 and assumptions A-01 to A-16 are accepted as recommended. Open items O-12 to O-15 and competitor-review candidate R-01 (scoring through network drops; A-06 stands meanwhile) were unresolved and have now all been settled (C-69 to C-73) ahead of Module 5 design. Phase 2 (architecture and UX) not started: no HLD, LLD, database design or API contracts exist yet.
Last updated: 2026-12-15

Statuses: **Confirmed** (agreed by owner) · **Proposed** (recommended, awaiting answer) · **Open** (not yet discussed) · **Superseded** (replaced by a later decision)

## Confirmed (carried from project brief)

| ID | Decision |
|----|----------|
| C-01 | One owner per tournament; organizer may own several concurrent tournaments, edits one at a time; data fully isolated per tournament. |
| C-02 | Roles: Organizer, one dedicated Scorer login per tournament, Player/helper via registration URL, Viewer via viewer code. |
| C-03 | Required approved pool = teams × exact squad size (default 6 × 8 = 48); approvals beyond that are blocked. |
| C-04 | Auction: virtual points, organizer-entered bids, feasibility-checked bids, two rounds, Round 2 automatic sales at base price. |
| C-05 | Paid purse top-ups: fixed terms, equal credit to every team, idempotent, capped activations. |
| C-06 | Match rules: configurable playing side, overs, bowling pattern, no consecutive overs, last-batter option, free-hit option. |
| C-07 | **Tie policy is organizer-selected per tournament.** Default: tied league match = 1 point per team (no Super Over); knockout/playoff tie = Super Over. Alternative: Super Over for every tied match. |
| C-08 | Scoring controls 1D, 2D, Box Out, No-ball, Wide, Wicket (no 6 button), with behaviour per brief section 9. |
| C-09 | Corrections pause the match, organizer approves/rejects, result becomes Official only on organizer approval; standings update only after that. **Updated 2026-12-24:** controlled by per-tournament setting `requireOrganizerResultApproval` (default `true`). When set to `false` for friendly/trusted-scorer leagues, submitting the scorecard marks it `OFFICIAL` immediately and updates standings/leaderboards (organizer can still reopen). |
| C-10 | **League points (confirmed 2026-12-12, was P-01):** default Win 2, Tie 1 each, No result 1 each, Loss 0. Stored per tournament; the organizer may edit the values until the first league result becomes Official, after which they are locked. Reusable via settings templates. |
| C-11 | **Super Over in a league match (confirmed 2026-12-12, was P-02):** applies only under the "Super Over for every tied match" policy. Super Over winner records a normal Win (win points, default 2), loser a normal Loss (0). Both are flagged "(SO)" in the table and match history. The Tie column is not used. |
| C-12 | **Ranking tie-breakers (confirmed 2026-12-12, closes part of O-01):** default order is Points → Wins → Net run rate → Head-to-head → recorded random draw by organizer. The organizer may reorder Wins, Net run rate and Head-to-head while creating the tournament. When three or more teams are level, each criterion is applied among only those teams. Points is always first and the recorded random draw always last. The order stays editable during setup and locks when the first league result becomes Official (same lock as C-10). *(Details confirmed 2026-12-12, was P-10.)* |
| C-13 | **Net run rate (confirmed 2026-12-12, was P-03):** standard cricket method. NRR = (total runs scored ÷ total overs faced) − (total runs conceded ÷ total overs bowled), with overs converted from balls (3.2 overs = 20 balls = 3.333). An innings that closes early because only one batter remains counts as the full overs quota. A successful chase uses balls actually faced. Super Over runs and balls are excluded. No-result matches are excluded. Reduced-overs matches use the reduced quota (C-18). |
| C-14 | **Guiding principle (confirmed 2026-12-12):** where BoliBazz needs a cricket rule that the brief does not define, use the established standard (ICC playing conditions, the MCC Laws of Cricket, or common franchise-league practice such as the IPL). Depart from it only for the confirmed box-cricket rules or an explicit owner decision. |
| C-15 | **Playoff format (confirmed 2026-12-12, closes part of O-02):** for "league plus playoffs", the organizer picks one format at setup. **Top-4 semi-finals (default):** 1v4, 2v3, then the winners play the final. **IPL-style playoff:** Qualifier 1 (1v2, winner to the final), Eliminator (3v4, loser out), Qualifier 2 (Q1 loser v Eliminator winner), then the final. **Top-2 final:** 1v2. Qualifiers and seeds come from the final league table (C-10, C-12, C-13). Playoff fixtures are created only after every league result is Official. Validation: the Top-4 and IPL formats need at least 4 teams, and the Top-2 final needs at least 3. The playoff format locks when the auction starts (C-31; this replaces the earlier "locks at the first Official league result", see S-03). |
| C-16 | **Tied Super Over (confirmed 2026-12-12, closes part of O-03):** ICC standard. Play further Super Overs until there is a winner. A bowler from a previous Super Over cannot bowl the next one, and a batter dismissed in any previous Super Over cannot bat again. If the organizer records that play cannot continue (light, time, venue): a playoff goes to the higher league seed; a knockout-only tournament uses a recorded random draw; a league match under "Super Over for every tied match" stays tied with 1 point each. Every Super Over and any fallback is kept in the match history. |
| C-17 | **Super Over composition (confirmed 2026-12-12):** ICC format adapted for box cricket. Each side bats 1 over. Each team nominates 3 batters and 1 bowler from its match lineup. 2 wickets end the innings. The team that batted second in the match bats first. The match's box-cricket scoring applies (1D, 2D, Box Out, wides, no-balls, free hit if enabled). "Last batter plays alone" does not apply, and no pending free hit carries over from the main match. |
| C-18 | **Interrupted or abandoned matches (confirmed 2026-12-12, closes O-03):** no target revision in the MVP. Before the toss, the organizer may reduce overs equally for both sides; NRR then uses the reduced quota. After an interruption the organizer either **suspends** the match (it resumes later from the same ball, reserve-day style, with full ball history kept) or **abandons** it. Abandoned = No result: league match gives 1 point each and is excluded from NRR; playoff advances the higher league seed; knockout-only uses a recorded random draw. Viewers see "Suspended" or "Abandoned – No result" with the reason. DLS is future scope. |
| C-19 | **Forfeits and walkovers (confirmed 2026-12-12, closes O-10):** the organizer records a walkover before the toss with a reason. The team present gets W (WO) and win points; the absent team gets L (WO) and 0. Excluded from NRR and player statistics. In a playoff, the team present advances. If both teams are absent: league match = "Abandoned – both absent", 0 points each, excluded from NRR; playoff match = organizer reschedules. |
| C-20 | **Reopening an Official result (confirmed 2026-12-12, closes O-07):** an Official result is reopened, with a reason, to correct a scoring error (MCC Law 16.10), either directly by the organizer or when the organizer approves a scorer's proposal (C-33; the original "only the organizer can reopen" wording is superseded, S-04). The original entry, change, reason, and time are kept in the audit history. On re-approval, scores, player figures, points, and NRR are recalculated. Bracket effects: if no affected downstream fixture has started, qualification, seeding, and playoff fixtures are regenerated; once an affected fixture has started, the table and statistics are corrected but qualification, seeding, and advancement stand, with the note "Qualification fixed when playoffs began". A playoff result may change its winner only until the next-round fixture it feeds has started; after that, only player statistics can be corrected. While reopened, viewers see "Under correction" on that match and the table keeps the previous Official values until the organizer re-approves *(confirmed 2026-12-12, was P-10)*. |
| C-21 | **Fixture creation (confirmed 2026-12-12, was P-11; owner answer "B", then clarified "D: fixtures in round robin or knockout are decided while configuring tournament"):** fixtures are system-generated only. The fixture structure is decided by the format chosen at tournament setup: round-robin for the league stage (standard circle method), knockout bracket for knockout, and C-15 playoff fixtures after the league. The organizer cannot add, delete, or re-pair fixtures; they may set only date, time, and court. If team count or format changes during setup, the fixture list is regenerated and the impact is shown. Playoff and later knockout-round slots show placeholders ("Winner SF1") until filled by Official results. League pairings and the full knockout bracket are generated at setup from the configured team names, before the auction *(confirmed through C-24)*. Lock point: see C-31. |
| C-22 | **Round-robin meetings (confirmed 2026-12-12):** the organizer chooses at setup between single round-robin (default) and double round-robin. Setup shows the effect immediately (6 teams: single = 15 league matches, 5 per team; double = 30, 10 per team). Both meetings count in one table, and head-to-head (C-12) combines both results; if head-to-head is level (1–1), the next criterion applies. Group stages are future scope. |
| C-23 | **Knockout byes (confirmed 2026-12-12; owner: "bye only if team number is odd, otherwise knockout"):** a knockout-only tournament uses a recorded random draw at setup. No power-of-2 padding. In each round, if the number of teams still in is even, everyone plays; if it is odd, exactly one team gets a bye to the next round. Total matches = teams − 1. Examples: 6 teams → round 1 has 3 matches (3 winners), round 2 has 1 match plus 1 bye, then the final; 5 matches. 5 teams → round 1 has 2 matches plus 1 bye, round 2 has 1 match plus 1 bye, then the final; 4 matches. 4 or 8 teams → no byes. "Odd" is checked each round, not only on the starting team count, because 6 teams produce 3 winners *(confirmed through the answer to P-14)*. |
| C-24 | **Who receives a knockout bye (confirmed 2026-12-12, was P-14):** the recorded random draw at setup fixes the whole bracket, including bye slots (e.g., 6 teams: "SF: Winner M1 v Winner M2; Winner M3 to the final"). No team receives a second bye if another arrangement avoids it (5 teams: the round-1 bye team must play in round 2). The full route is visible to viewers before the first ball. |
| C-25 | **Pairs-only and zone awards (confirmed 2026-12-12, closes O-04):** when "last batter plays alone" uses pairs-only, pairs-only applies only to physically completed runs, including runs completed on wides and no-balls. 1D and 2D awards and wide/no-ball penalties always count in full. Example: solo batter at 38/5 → 1D = 39/5 → 2D = 41/5 → wide with 1 completed run = 42/5. |
| C-26 | **Role feasibility at approval (confirmed 2026-12-12, closes O-05):** approvals that make the pool impossible to complete are blocked immediately: a role above its pool maximum (teams × role max), or too few remaining places to meet unmet role minimums (teams × role min). The block states the reason; the application stays pending; for dual-skill players the screen suggests a role that works. The approval screen always shows remaining places by role and warns as limits get close. Approved roles can be changed until the auction starts, each change rechecked, and full feasibility (headcount, role limits, purses) is rechecked at auction start. |
| C-27 | **Withdrawal after approval, before the auction (confirmed 2026-12-12, O-06 part 1):** the organizer marks the player Withdrawn with a reason; the record is kept, not deleted. The place reopens and the auction cannot start until the pool is full again. The screen shows open places and the roles that fit. The organizer approves a replacement from pending paid applicants under the normal checks (C-26); there is no automatic promotion. Fee treatment follows C-30. |
| C-28 | **Withdrawal after sale (confirmed 2026-12-12, O-06 part 2; owner: "A, find replacement; if not found then play with one player short"):** withdrawals of sold players are recorded only after the auction ends. The organizer looks for a replacement among pending paid applicants whose declared skills fit the team's role limits; the replacement joins that team directly at base price, with no re-auction, and the purse history shows the sale price refunded and the base price charged. The withdrawn player's past statistics stay. The replacement is eligible from the next fixture whose lineup is not locked. **If no suitable replacement is found, the team continues one player short** (see C-29). |
| C-29 | **Playing short-handed (confirmed 2026-12-12, closes O-06):** a team may play at most one player short of the configured playing side; the opponent keeps its full side. The innings still closes when one batter remains, so the short team has one fewer wicket ("last batter plays alone" applies as configured). The lineup check revalidates the bowling pattern for the smaller side. If a team cannot field playing side − 1, the walkover rule (C-19) applies. No player may bat twice. |
| C-30 | **Registration fee and refunds (confirmed 2026-12-12, closes O-08):** the organizer sets the fee amount and a default refund policy at setup (editable per tournament, reusable in templates), and both are shown on the registration form before payment. Default policy: full refund for withdrawal before the auction; no refund after the auction starts; full refund for paid applicants never approved, when the organizer releases them from the replacement list. The organizer may record a different amount with a reason. Refunds are cash-out entries, kept separate from registration fees and purse top-ups, private to the organizer, and protected against duplicate recording. Example (₹300): Sameer withdraws before the auction → ₹300 refunded; Arjun withdraws after the sale → ₹0; Ajay and Mohan released unused → ₹300 each. |
| C-31 | **Fixture lock point (confirmed 2026-12-12):** tournament format, team count, round-robin type, playoff format, and all generated pairings (including the knockout draw) lock when the auction starts. Date, time, and court remain editable until each fixture's toss. The setup screen explains the lock when an edit is attempted. |
| C-32 | **Correction that reopens an innings (confirmed 2026-12-12, review D2):** if an approved correction shows an innings ended by mistake (for example a typo recorded a final wicket, or one ball was still due), the innings is restored and the remaining balls are played. The reverse case and the effect on an innings already started are open (O-13, O-14). |
| C-33 | **Who proposes ball corrections (confirmed 2026-12-12, review D3):** the scorer may propose a correction to any delivery during a live match, between innings, after submitting the scorecard, and after the result is Official. A proposal has no effect until the organizer approves it. Approving a proposal on an Official result reopens it under the C-20 rules (bracket protection, "Under correction"). The organizer may also reopen a result directly. Supersedes the "only during a live match" and "only the organizer can reopen" wording (S-04). |
| C-34 | **Returning a submitted scorecard (confirmed 2026-12-12, review D4):** while a result is "Awaiting organizer confirmation", the organizer may return it to the scorer with a reason. Viewers see "Returned for correction"; the scorer proposes corrections (C-33) and resubmits. |
| C-35 | **Undoing a bid (confirmed 2026-12-12, review D5):** before closing a player, the organizer may undo the latest bid on that player. The undo is recorded in the auction history and shown live to viewers; the previous highest bid becomes current again. Only the latest bid can be undone, and nothing can be undone after the player is closed. |
| C-36 | **One live match per scorer login (confirmed 2026-12-12, review D6):** the scorer login may have only one match in progress at a time, on one device. Starting a second match, or scoring the same match from a second device, is blocked. |
| C-37 | **Organizer may score (confirmed 2026-12-12, review D8, was A-04):** the organizer may record the toss and score a match, for example on a second court while the scorer is busy (C-36). Organizer-entered balls are labelled as such. Corrections to them follow the same proposal-and-approval record. |
| C-38 | **Auction settings lock (confirmed 2026-12-12, review D8, was A-13):** squad size, role limits, purse, base and group prices, increment and top-up terms lock when the auction starts. |
| C-39 | **Credential resets (confirmed 2026-12-12, review D8):** the organizer can regenerate the viewer code and reset or disable the scorer login; old credentials stop working immediately. |
| C-40 | **Dot control (confirmed 2026-12-12, review D8, was A-14):** the scorer has a Dot control for a legal delivery with no runs and no wicket. |
| C-41 | **Top-up timing (confirmed 2026-12-12, review D8):** top-ups can be activated only between players (not while a player's bidding is open), in either round. |
| C-42 | **Running between wickets (confirmed 2026-12-12, review D8, was A-11):** on a legal delivery or a no-ball that doesn't reach a 1D/2D zone, batters may run. Completed runs go to the batter (on a no-ball, in addition to the 1-run penalty), and odd completed runs change ends. |
| C-43 | **Price-group assignment (confirmed 2026-12-12, review D8):** the organizer may assign a player to a price group at or after approval, until the auction starts. |
| C-44 | **Play during a pending correction (confirmed 2026-12-12, review D1, option B):** while a correction request in a live match awaits the organizer, play stops on the field and no new ball is entered. The organizer is alerted. Viewers see the current scorecard with "Correction under review". Play and scoring resume after the decision. |
| C-45 | **Big-screen auction display (confirmed 2026-12-12, after competitor review R-02):** a read-only "Big screen" layout of the viewer portal for a TV or projector, opened with the viewer code. It shows the player on the block (photo, name, role, set, price group, opening price), the current highest bid and leading team, the last few bids, every team's remaining purse, filled places (for example 5/8) and role counts against limits, round and set progress (for example "Round 1 · Bowlers · 9 of 16 left"), and banners for Sold, Unsold, Automatic sale, Bid undone and Top-up. No controls and no private data. Updates within the live-update target. After the auction it cycles through the final team-wise squads. |
| C-46 | **Squad exports and share cards (confirmed 2026-12-12, after R-03):** the organizer can download (a) a **team-wise squads PDF** (team name and logo; each player's photo, name, role, price and how acquired: bid, automatic sale or replacement; purse spent and left); (b) an **Excel workbook** with team-wise squads, the full sale log (round, price, bid or automatic), Round 1 unsold players and purse history (start, top-ups, spent, remaining); (c) a **sold-player share card** image as soon as each player is sold; and (d) a **team squad card** image per team. Exports never contain contact details, fees, refunds, pending applications or top-up cash records. Each export shows "As of <date and time>" so post-auction replacements are clear. |
| C-47 | **Player photo at registration (confirmed 2026-12-12, after R-05):** the registration form has a photo upload (camera or gallery), also available to a helper. The organizer can replace or remove a photo. A pending, rejected or released applicant's photo is private to the organizer; it's shown to viewers only after approval (auction cards, big screen, squads, share cards, leaderboards). The form says this before submission. Photos are never copied when settings are reused. Whether a photo is required is P-17. |
| C-48 | **Leaderboards (confirmed 2026-12-12, after R-04; owner: "after each and every match"):** the tournament has three leaderboards: **Most runs**, **Most wickets** and **MVP**. They update every time a match result becomes Official (consistent with C-09), and are recalculated when a reopened result is re-approved. They're visible to viewers and the organizer. They include league, playoff and knockout matches; Super Over deliveries and walkovers are excluded, and deliveries actually bowled in an abandoned match count (A-16). Tie order and the MVP formula are P-18 and P-19. |
| C-49 | **Qualification outlook (confirmed 2026-12-12, owner request):** in a round-robin league stage, once at least **50% (config)** of league matches are Official (6 teams single round-robin: from the 8th of 15), each team shows its qualification status for the next round: **Qualified**, **Eliminated** or **In contention**, with what it needs (for example "Win 1 of 2 remaining to qualify for sure", "Must win and needs Kings to lose", "May come down to NRR"). It's recalculated after every Official result and uses Official results only. The cut-off comes from the playoff format (Top-4 or IPL-style: 4 places; Top-2 final: 2). Exact content of "how much needed" is P-20; league-only and knockout behaviour is P-21. |
| C-50 | **Spectator reach (confirmed 2026-12-12, hosting discussion):** viewers must be able to follow the auction, live scores, results and standings **from anywhere on the internet**, not only at the venue. Players and helpers must also be able to register online before match day. Hosting budget: **₹0 per month is a hard limit** (updated 2026-12-13; the earlier ₹100–500 ceiling is superseded by S-05); temporary credits excluded. Java Spring Boot is the only fixed technology. Photos and logos may go in Google Drive or the database. See `architecture/01-platform-and-hosting-options.md`. |
| C-51 | **Organizer access is invite-only (confirmed 2026-12-13, owner answer "A", closes O-16 and settles A-03; updated by C-75 on 2026-12-24):** there's no public organizer sign-up. A **platform admin** (the owner of the BoliBazz installation) creates each organizer account and shares a one-time setup link (originally a temporary password; replaced by C-75). A forgotten organizer password is reset by the platform admin from `/admin`; no email is sent. The platform admin can also disable and re-enable organizer accounts. Scorer logins are still created and reset by each tournament's organizer (C-39). |
| C-52 | **Hosting (confirmed 2026-12-13, was P-26):** Oracle Cloud Always Free Arm VM in Mumbai or Hyderabad, Docker Compose (Caddy HTTPS + app + PostgreSQL), ₹0 recurring. Fallback only if Oracle sign-up fails: Render free web + Neon free Postgres with no card on file. Laptop stack only as an emergency procedure. Never upgrade the Oracle account to Pay As You Go. |
| C-53 | **Database (confirmed 2026-12-13, was P-23):** PostgreSQL (current supported major) on the same server as the app, Flyway migrations. |
| C-54 | **Frontend and API (confirmed 2026-12-13, was P-22; owner: "one JAR or separate deployment both OK, but maintain security, and the backend must be testable from REST endpoints"):** React + TypeScript PWA built into the Spring Boot JAR (one deployable). The backend is a complete REST API usable without the UI, documented with OpenAPI, with Swagger UI and a Bruno/Postman collection kept in the repository, and an API-level test for every acceptance criterion. Swagger UI is on locally and in staging; in production only for a signed-in platform admin. The API applies exactly the same security as the screens (session + CSRF, tournament guard, rate limits). |
| C-55 | **Live updates (confirmed 2026-12-13, was P-25):** Server-Sent Events with per-tournament event sequence numbers and replay on reconnect; automatic 3–5 s polling fallback; idempotency key on every bid, ball, sale, top-up and payment write. |
| C-56 | **Images (confirmed 2026-12-13, was P-24):** photos and logos resized (~256 px WebP) and stored in PostgreSQL. Google Drive is used only for off-site backup copies. |
| C-57 | **Backups (confirmed 2026-12-13, was P-27):** automatic `pg_dump` nightly, after the auction closes and after each match day, copied to Oracle Object Storage and the owner's Google Drive (14 daily + 8 weekly kept); per-tournament export/import file; restore tested in staging. |
| C-58 | **Web address (confirmed 2026-12-13, was P-28):** free dynamic-DNS subdomain pointing at the server, HTTPS by Caddy + Let's Encrypt; bare IP with a Let's Encrypt IP certificate as fallback. Provider chosen and its free terms verified at first deployment. No paid domain. |
| C-59 | **Settings reuse (confirmed 2026-12-13, was P-29, owner chose "Both"):** (a) "Copy settings from <earlier tournament>" when creating one; (b) **named templates** owned by the organizer (e.g. "6×8 five-over standard"), created with "Save settings as template", renamable and deletable, selectable when creating a tournament. Both carry all rules and price groups, optionally team names and logos; neither ever carries players, photos, payments, sales, scores, viewer code, registration link or scorer login. A template is a snapshot: later edits to the tournament don't change it, and vice versa. |
| C-60 | **Team rows follow team count (confirmed 2026-12-13, was P-30):** 6 → 8 adds "Team 7" and "Team 8"; lowering removes the highest-numbered teams after a confirmation naming any custom names or logos lost. Only before the auction starts (C-31). |
| C-61 | **Match-settings lock (confirmed 2026-12-13, was P-31):** playing side, overs, bowling pattern, last-batter rule, solo run counting, free hit and tie policy lock at the tournament's first toss. Reducing overs for one match before its own toss stays allowed (C-18). |
| C-62 | **Fee lock (confirmed 2026-12-13, was P-32):** the registration fee locks at the first verified payment; the refund policy stays editable (C-30 allows per-case amounts with a reason). |
| C-63 | **Setup limits (confirmed 2026-12-13, was P-33, owner chose "Wider limits"):** teams 2–32, squad size 2–25, playing side 2 to squad size, overs per side 1–50 (platform settings, changeable later). The largest tournament is 32 × 25 = 800 players and a double round-robin of 992 league matches, so the auction feasibility check, fixture generation and the qualification outlook (E-52) must be load-tested at these maximums. |
| C-66 | **Module 1 accepted (2026-12-13):** ownership and setup are complete (111 automated tests, 17-step phone browser demo in docs/demo/module-1). Docker Compose and the backup/restore drill move to module 7 (staging). A Windows run is not yet confirmed. Next: the Module 2 design (registration and payments) for owner approval before coding. |
| C-67 | **Payment before approval (confirmed 2026-12-13, was A-02):** the organizer cannot approve an applicant until cash payment is verified; approve is blocked with "Verify payment first." Keeps BR-REG-03's "only paid and approved players enter the auction" guaranteed at the approval step itself, not just checked later at the auction. |
| C-69 | **Short-handed bowling pattern (confirmed 2026-12-14, closes O-12):** when a short-handed team's available players can't cover a fresh-bowler-every-over (or custom) pattern, one already-used bowler may bowl one extra over, as long as it isn't their second **consecutive** over (BR-MAT-04 still applies). The short-handed team picks which bowler repeats. The batting side's organizer/captain must confirm, before that over, that a repeat bowler will be used — they don't choose or veto who it is, only that it happens. No bonus runs or other penalty attach to the over. If the batting side does not confirm, it is treated as BR-WDR-07 (walkover). |
| C-70 | **Correction invalidates later balls (confirmed 2026-12-15, closes O-13):** if an approved correction shows an innings should have ended earlier (target already reached, or the last wicket fell sooner than recorded) or makes a later over's recorded bowler illegal, every ball recorded after that point is voided. Voiding requires explicit organizer approval before the correction is applied — it is never automatic. If the organizer declines, the correction is not applied and the original record stands. |
| C-71 | **Correction reopens innings 1 after innings 2 has started (confirmed 2026-12-15, closes O-14):** innings 1 reopens per C-32 and must be completed again. Innings 2's already-recorded balls are kept, not discarded, but innings 2 is suspended (no further scoring accepted) until innings 1 is properly closed again; scoring then resumes in innings 2 from where it left off. |
| C-72 | **One scorer login per live match stands (confirmed 2026-12-15, closes O-15):** C-36/C-37 are unchanged — simultaneous matches on two courts need the organizer to score the second match themselves. No second concurrent scorer session per tournament in Module 5. |
| C-73 | **Network-drop resilience for scoring (confirmed 2026-12-15, closes R-01; updated 2026-12-30):** the scoring API guarantees idempotency via `Idempotency-Key` + `If-Match` version chaining so a dropped connection is retried, never duplicated. The scorer UI keeps a small client-side FIFO retry queue in `localStorage` (`offlineBallQueue.ts`) for unsent deliveries while offline, shows a clear "not saved yet / queued" state, and flushes automatically when connectivity returns. There is no full offline database or multi-device sync engine; A-06 (scorer normally has a working connection) still stands. |
| C-74 | **Points/NRR ranking engine ships in Module 5, not Module 6 (confirmed 2026-12-15, closes P-49):** since the actual trigger for recalculating points/NRR/tie-breakers is "organizer approves an Official result" (BR-COR-05), a pure-Java ranking engine (same pattern as `ImpactCalculator`/`RulesValidator`) is built as part of Module 5's Official-result pipeline. It fills playoff placeholders (BR-FIX-04) and computes the point/NRR effect of walkovers and abandonments (BR-INT-03/05/06) as part of that same pipeline. Module 6 only reads the results it produces for viewer/standings/leaderboard screens — no standalone ranking engine in Module 6. |
| C-75 | **Strict admin vs organizer separation & one-time setup/reset links (confirmed 2026-12-24, updates C-51):** the platform admin role is governance-only and cannot create or run tournaments or templates (returns 403; signs in directly to `/admin`). Creating an organizer or resetting an organizer's password issues a one-time, 24-hour shareable URL (`/set-password?token=...`, stored SHA-256 hashed) instead of a temporary password; any prior unused link is invalidated and resetting ends open sessions. Organizers who forget their password can submit a rate-limited request on `/forgot-password` (generic confirmation to prevent username enumeration), which appears on `/admin` for the admin to issue a one-time reset link or dismiss. Signed-in organizers and admins also have a **Change password** link in the header. |
| C-76 | **Rule-based bowler selection & special permission override (confirmed 2026-12-25):** during live scoring, bowler selection enforces the configured bowling pattern (`FRESH_EVERY_OVER` = 1 over per bowler; `CUSTOM` = pattern quotas) and hides bowlers who have already completed their allowed overs. If a player is injured or unable to bowl, the scorer can enable **Special permission** to select an already-used bowler (still respecting BR-MAT-04 no-consecutive-overs), which is recorded in the audit log (`SPECIAL_BOWLER_PERMISSION_USED`). |
| C-77 | **Optional Fielder player role & Excel mapping (confirmed 2026-12-31):** adds `FIELDER` alongside `BATSMAN`, `BOWLER`, and `ALL_ROUNDER` across registration, Excel import/template (accepts `Fielder`, `filder`, `field`), approval, auction lots, squads, exports, and viewer screens. Defaults to `min = 0` and `max = squadSize` so existing tournament setups remain valid without extra required limits. Players register as a Fielder by leaving both Batting and Bowling unchecked (or specifying Fielder in Excel). Excel `Captain` maps to `ALL_ROUNDER` (assigned to teams in the Chitthi draw). Numeric `Base Price` amounts in Excel are automatically matched/created as price groups and linked to the imported applicant, and preserved during bulk approval. |
| C-78 | **One player per (role, base price) category per team (confirmed 2026-12-31, updates BR-AUC-04):** each team can purchase/hold at most one active player for each combination of skill category (`role`) and base price (`openingPrice` / group price / default base price). Once a team has a player from e.g. `Batsman – ₹300`, it is automatically blocked from bidding on or being allocated another player from `Batsman – ₹300`. Enforced globally across `BidRules`, `AllocationSolver`, and auction start (if any `(role, base price)` bucket has more remaining players than teams, starting the auction is rejected with a clear error). |
| C-79 | **Man of the Match override & 1D/2D/4B/4R/DOT stats across UI and exports (confirmed 2026-12-31, extends P-19/C-48):** every Official match displays **Man of the Match** on the scorecard, big screen match view, and fixtures list. By default it is auto-selected as the highest MVP scorer (P-19; tie-break: most runs). The organizer may optionally set or clear a manual override (any squad member from either competing team) while the match is awaiting confirmation or Official. Per-player `1D`, `2D`, `4B` (boundary four), `4R` (running four), wickets (`W`), and dot balls (`DOT`) are shown on the scorecard (including bowling `DOT`), leaderboards (Most runs and Most wickets), match-by-match drilldowns, and in an organizer-only Match Stats Excel workbook (`match-stats.xlsx`). |
| C-68 | **Top-ups credit only the requesting team, as a paid penalty (confirmed 2026-12-14, supersedes part of C-05/BR-TOP-02):** a top-up activation is per-team, not shared. The organizer activates a top-up **for one named team**; only that team's purse is credited the fixed points amount. The real-money fee is paid by (or attributed to) that same team. Other teams receive nothing from that activation. The activation cap (BR-TOP-03) is still tracked per tournament across both rounds combined, not per team. Idempotency (BR-TOP-02's "exactly once" guarantee) and the "between players only" timing rule (BR-TOP-06/C-41) are unchanged, just scoped to the one team per activation. |
| C-65 | **Sign-in lock-out per device (confirmed 2026-12-13, owner chose option B; replaces the account-wide lock in LLD §2):** 5 wrong passwords for one username from one internet address lock sign-in for that username from that address for 15 minutes. The same username from another phone or network still signs in, so nobody can lock an organizer or scorer out on match day just by knowing the username. Unknown usernames are counted the same way, so the answers never reveal which usernames exist. The per-address limit of 20 sign-in attempts a minute stays. Example: someone types 5 wrong passwords for "vikas" on venue Wi-Fi → that Wi-Fi gets "Try again at 19:42"; Vikas on mobile data signs in normally. |
| C-64 | **Delete vs archive (confirmed 2026-12-13, was P-34, with owner addition):** (a) an organizer can delete a tournament only before any registration exists; afterwards only archive (read-only, hidden by default, restorable). (b) The **platform admin can permanently delete any tournament at any stage** (owner: "admin have manual to remove it", clarified as "Export first"): the app first creates the tournament export file and a full database backup automatically; the admin types the tournament name and gives a reason; a tombstone (name, owner, admin, time, reason, export file) stays in the platform audit log; all tournament data, including payments and photos, is removed. |

## Proposed (awaiting owner decision)

| ID | Topic | Recommendation |
|----|-------|----------------|
| P-15 | Big screen for matches | Add a match scoreboard to the Big screen mode: score, overs, current batters and bowler, last 6 balls, target and runs needed, free-hit indicator. Uses data already shown in the viewer portal. |
| P-16 | Who can download exports | Viewers can download the squads PDF, share cards and team cards (all public data). The Excel workbook stays organizer-only. |
| P-17 | Photo required? | Organizer setting at setup, default **optional**. Players without a photo show their initials. JPEG, PNG or WebP up to 5 MB, cropped square and resized automatically. |
| P-18 | Leaderboard order and length | Most runs: ties broken by higher strike rate, then fewer balls faced. Most wickets: ties broken by lower economy, then fewer runs conceded. MVP: equal points share a rank. Show the top 5, with the full list on tap. Each player row opens their match-by-match figures. |
| P-19 | MVP formula | Points per tournament *(config)*, locked at the first Official result: 1 per run scored, 12 per wicket credited to the bowler, 1 per dot ball bowled. Fielding isn't counted, because fielders aren't recorded. Each Official scorecard also shows the match's top MVP scorer as "Top performer". |
| P-20 | What "how much needed" shows | Points scenarios (wins needed, results needed from other matches, NRR-decider flag) **plus** the NRR margin for the team's next match, IPL-style: "If you bat first and score 50, win by at least 14 runs; if you chase 50, win within 3.4 overs." Awaiting owner choice (asked 2026-12-12). |
| P-21 | Outlook outside "league plus playoffs" | League-only: show title chances ("Can still finish 1st", "Champions", "Can't finish 1st") with the same rules. Knockout-only: not needed; the bracket already shows each team's route. |

## Acceptance criteria and examples drafted during discovery

These were drafted alongside the decisions above and are approved together with the requirements package. The maintained versions are in `requirements/05-acceptance-criteria.md`.

### Worked example (6 teams, 5 overs per side)

Results after round 1:
1. Strikers 60/3 beat Titans 52/5 — normal result.
2. Warriors 48/4 vs Kings 48/4 — tied after regulation; Kings win Super Over 11 to 8.
3. Panthers vs Royals — recorded as No result.

Standings under default tie policy (league tie = 1 point each, no Super Over is played):

| Team | P | W | L | T | NR | Pts |
|------|---|---|---|---|----|-----|
| Strikers | 1 | 1 | 0 | 0 | 0 | 2 |
| Kings | 1 | 0 | 0 | 1 | 0 | 1 |
| Warriors | 1 | 0 | 0 | 1 | 0 | 1 |
| Panthers | 1 | 0 | 0 | 0 | 1 | 1 |
| Royals | 1 | 0 | 0 | 0 | 1 | 1 |
| Titans | 1 | 0 | 1 | 0 | 0 | 0 |

Acceptance criteria for C-10:
- Given default points, when the Strikers v Titans result is approved as Official, Strikers gain 2 points and Titans 0.
- Given a no-result approved as Official, each team gains 1 point.
- Given a result still "Awaiting organizer confirmation", the table does not change.
- Given one Official league result exists, the points settings cannot be edited, and the screen explains why.

Acceptance criteria for C-11:
- Given the "Super Over for every tied match" policy, when Warriors 48/4 and Kings 48/4 tie and Kings win the Super Over 11 to 8, the Official result shows Kings W (SO) with 2 points and Warriors L (SO) with 0, and neither team's T column changes.
- Given the default tie policy, a tied league match does not prompt for a Super Over and gives each team 1 point.

Acceptance criteria for C-12:
- Given default order, Strikers (6 pts, 3 W, NRR +0.45) rank above Kings (6 pts, 2 W, NRR +1.20).
- Given the organizer set Net run rate before Wins at setup, Kings rank above Strikers.
- Given teams are level on every criterion, the table shows them as level until the organizer records a random draw, and the draw is stored in the audit history.
- Given a league result is Official, the tie-breaker order cannot be edited, and the screen explains why.

Acceptance criteria for C-13:
- Given 5 overs per side, Titans close at 40 after 3.2 overs and Strikers chase 41/2 in 4.0 overs, then match NRR is Strikers +2.25 and Titans −2.25.
- Given a league match decided by a Super Over, the Super Over runs and balls do not change either team's NRR.
- Given a No-result, neither team's NRR changes.
- Each team's standings row lets the user open the per-match runs and overs used in the calculation.

Acceptance criteria for C-15:
- Given 6 teams, Top-4 semi-finals and a final table of Strikers, Kings, Warriors, Panthers, Royals and Titans, the system creates Strikers v Panthers and Kings v Warriors, plus a final whose two places are filled by the semi-final winners.
- Given the IPL-style format, the system creates Q1 Strikers v Kings and the Eliminator Warriors v Panthers, then fills Q2 and the final as Official results arrive.
- Given one league result is still awaiting organizer confirmation, playoff fixtures are not created, and the screen explains why.
- Given 3 teams, the Top-4 and IPL formats cannot be selected, and the screen explains why.

Acceptance criteria for C-16:
- Given Qualifier 1 Strikers v Kings is tied and Super Over 1 is tied at 9, the scorer can start Super Over 2, and the previous Super Over bowlers and dismissed batters cannot be selected.
- Given the organizer records "play cannot continue" after a tied Super Over in Qualifier 1, Strikers (1st seed) advance, and the result shows the reason.
- Given a league match under "Super Over for every tied match" whose Super Over cannot be completed, each team gets 1 point and the T column increases.

Acceptance criteria for C-17:
- Given a tied match where Kings batted second, the Super Over starts with Kings batting, and the scorer must pick 3 Kings batters and 1 Strikers bowler from the match lineups.
- Given Kings lose a 2nd wicket on ball 4, their Super Over innings ends at 0.4 overs, and Strikers' target is shown.
- Given "last batter plays alone" is on for the tournament, the Super Over still ends at 2 wickets.
- Given a free hit was pending at the end of the main match, the first Super Over ball is not a free hit.

Acceptance criteria for C-18:
- Given 5 overs per side reduced to 4 before the toss, an innings that closes early counts as 4.0 overs in NRR.
- Given Kings are 30/1 after 2.3 overs chasing 56 and the organizer suspends the match, viewers see "Suspended", and on resumption the scorer continues from ball 2.4 with the same batters, bowler, and any pending free hit.
- Given the organizer abandons that league match, each team gets 1 point, and neither team's NRR changes.
- Given semi-final Kings (2nd) v Warriors (3rd) is abandoned, Kings advance to the final, and the result shows the reason.

Future scope: DLS target revision for interrupted matches; group stages (C-22).

Acceptance criteria for C-19:
- Given Titans cannot field a side, when the organizer records a walkover for Royals, Royals show W (WO) with 2 points, Titans L (WO) with 0, and neither team's NRR or player statistics change.
- Given a walkover in Semi-final 1, the team present appears in the final.
- Given both teams are absent from a league match, each team's Played count increases with 0 points, and the result reads "Abandoned – both absent".
- A walkover cannot be recorded after the toss.

Acceptance criteria for C-20:
- Given Panthers (4th) and Royals (5th) on 6 points and no semi-final started, when the organizer corrects a missed 2-run wide in Royals v Titans and re-approves it, Royals move to 4th, and Semi-final 1 becomes Strikers v Royals.
- Given Strikers v Panthers has started, the same correction updates the table and NRR, but Panthers keep their semi-final place, and the table shows "Qualification fixed when playoffs began".
- Given the final has started, reopening Semi-final 1 allows only player-statistics corrections, and the winner field is locked with an explanation.
- Viewers cannot reopen an Official result. The scorer can only propose a correction; it reopens the result only when the organizer approves it (C-33).

Acceptance criteria for C-26 (6 × 8; per team Bat 2–4, Bowl 2–4, AR 1–3):
- Given 46 approved (22 Bat, 20 Bowl, 4 AR), approving batting-only Rahul as Batsman is blocked with "The last 2 places must be All-rounders (6 needed, 4 approved)", and Rahul stays pending.
- Given the same state, approving dual-skill Priya as All-rounder succeeds.
- Given 24 Batsmen approved, approving a 25th Batsman is blocked because the pool maximum is 6 × 4 = 24.
- Given an approved player's role is changed before the auction to one that breaks feasibility, the change is blocked with the reason.

Acceptance criteria for C-28 and C-29 (8-a-side, squads of 8, 5 overs, fresh bowler every over):
- Given the auction is live, a sold player cannot be marked Withdrawn until the auction ends.
- Given Kings' squad is 3 Batsmen, 4 Bowlers, 1 All-rounder and Batsman Arjun (sold for 1,200) withdraws, Kiran can be added as Batsman or All-rounder but not as Bowler; Kings' purse history shows +1,200 refunded and −500 charged.
- Given no replacement is chosen, Kings can submit a 7-player lineup, and their innings closes at 6 wickets.
- Given Kings can field only 6, the lineup is rejected, and the organizer is directed to record a walkover (C-19).

Acceptance criteria for C-21:
- Given 6 teams and a league format, setup generates 15 fixtures in 5 rounds, each team playing once per round, with no missing or duplicate pairing.
- Given the organizer changes the team count from 6 to 8 during setup, the fixture list is regenerated to 28 matches, and the change is shown before saving.
- The organizer can edit a fixture's date, time, and court, but has no control to add, delete, or re-pair a fixture.
- Given Top-4 semi-finals, the final appears as "Winner SF1 v Winner SF2" until both semi-final results are Official.

Standings under "Super Over for every tied match" (with C-11):

| Team | P | W | L | T | NR | Pts |
|------|---|---|---|---|----|-----|
| Strikers | 1 | 1 | 0 | 0 | 0 | 2 |
| Kings | 1 | 1 (SO) | 0 | 0 | 0 | 2 |
| Panthers | 1 | 0 | 0 | 0 | 1 | 1 |
| Royals | 1 | 0 | 0 | 0 | 1 | 1 |
| Warriors | 1 | 0 | 1 (SO) | 0 | 0 | 0 |
| Titans | 1 | 0 | 1 | 0 | 0 | 0 |

Row order among equal points follows C-12. Strikers and Kings both have 2 points and 1 win; Strikers rank first on NRR (+1.60 against Kings' 0.00, because Kings and Warriors each get 48 runs off 5 overs for and against). Panthers and Royals are level on every criterion and stay level until the organizer records a draw.

Worked example for C-49 (6 teams, single round-robin, Top-4 semi-finals, after 12 of 15 matches; last round: Strikers v Titans, Kings v Panthers, Warriors v Royals):

| Team | P | Pts | Max possible | Outlook |
|------|---|-----|--------------|---------|
| Strikers | 4 | 8 | 10 | **Qualified** – only Kings can reach 8 |
| Kings | 4 | 6 | 8 | **Qualified** – at worst level on 6 with Panthers and Warriors, and Royals (max 4) and Titans (max 2) can't pass them |
| Warriors | 4 | 4 | 6 | **In contention** – win and qualify; lose and it goes to NRR against Royals (and Panthers, if Panthers also lose) |
| Panthers | 4 | 4 | 6 | **In contention** – win and qualify; lose and still qualify unless Royals beat Warriors, which makes a three-way NRR decider on 4 points |
| Royals | 4 | 2 | 4 | **In contention** – must beat Warriors, then needs NRR to finish above Warriors (and Panthers if Panthers lose) |
| Titans | 4 | 0 | 2 | **Eliminated** – four teams already have 4 points or more |

Under the "win" wording, a tie or no-result (1 point each) is also considered; for example, a Warriors v Royals no-result puts Warriors on 5 and qualifies them.

## Open

| ID | Topic |
|----|-------|
| O-01 | Closed by C-12 and C-13. |
| O-02 | Closed by C-15, C-23, C-24. |
| O-03 | Closed by C-16 and C-18. |
| O-04 | Closed by C-25. |
| O-05 | Closed by C-26. |
| O-06 | Closed by C-27, C-28, C-29. |
| O-07 | Closed by C-20. |
| O-08 | Closed by C-30. |
| O-09 | Closed by C-21 to C-24. |
| O-10 | Closed by C-19. |
| O-11 | Closed by C-44 (play stops during a pending correction). |
| O-12 | **Closed by C-69 (2026-12-14).** Was: a team playing one short can't cover the bowling pattern (8-a-side, 8 fresh-bowler overs, 7 players). |
| O-13 | **Closed by C-70 (2026-12-15).** Was: a correction shows an innings should have ended earlier (target reached or last wicket fell sooner), or makes a later over's bowler illegal. |
| O-14 | **Closed by C-71 (2026-12-15).** Was: a correction reopens innings 1 (C-32) after innings 2 has started. What happens to the innings 2 balls already recorded? |
| O-15 | **Closed by C-72 (2026-12-15).** Was: with one scorer login limited to one live match (C-36), simultaneous matches on two courts need the organizer to score the second (C-37). |
| O-16 | **Closed by C-51 (2026-12-13).** Was: who can become an organizer and how a forgotten password is recovered. Recommendation **A: invite-only** (platform owner creates organizer accounts with username + password and resets passwords from an admin screen; no public sign-up, no email needed at ₹0). Alternatives: B open sign-up with email resets (needs a domain for reliable email), C Sign in with Google. |

## Superseded

| ID | Was | Replaced by |
|----|-----|-------------|
| S-01 | Multiple general-purpose staff editors | C-01/C-02 single owner plus dedicated scorer |
| S-02 | Warning-only when a team spends its full purse | C-04 feasibility-checked bids |
| S-03 | Playoff format locks at the first Official league result (original C-15 wording) | C-31: locks when the auction starts |
| S-04 | Corrections only during a live match; only the organizer can reopen an Official result (brief §10 wording, original C-20) | C-33: the scorer may propose corrections at any time, effective only on organizer approval |
| S-05 | Hosting budget "₹0 preferred, ceiling ₹100–500 per month" (2026-12-12) | C-50 updated 2026-12-13: ₹0 per month is a hard limit; paid domain removed (P-28) |
| S-06 | "Equal credit to every team" for top-ups (original C-05/BR-TOP-02 wording) | C-68: top-ups are per-team, credit only the requesting team, paid as a penalty |

## Requirements package

The consolidated requirements are in `docs/requirements/`. Business rules there trace back to the IDs in this log.
