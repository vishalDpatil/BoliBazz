# BoliBazz – Acceptance Criteria

Version: 1.2 draft for requirements approval (adds display, exports, photos, leaderboards and qualification outlook) · Date: 2026-12-12
Format: **Given** (starting state) · **When** (action) · **Then** (expected result). Each criterion names the rules it verifies. These become automated tests in the build phase.

Unless stated otherwise, the example tournament is: 6 teams (Strikers, Kings, Warriors, Panthers, Royals, Titans) × squads of 8 = 48 places; purse 10,000; base price 500; minimum increment 50; per-team role limits Batsman 2–4, Bowler 2–4, All-rounder 1–3; 5 overs per side; fee ₹300.

---

## Access and isolation

| ID | Criterion | Rules |
|----|-----------|-------|
| AC-ACC-01 | Given the organizer owns "Diwali Cup" and "Sunday League", when they record a bid in Diwali Cup, then no Sunday League screen, viewer feed or API response shows it. | BR-ACC-02 |
| AC-ACC-02 | Given the Diwali Cup scorer login, when it tries to open any Sunday League fixture, then access is refused. | BR-ACC-03 |
| AC-ACC-03 | Given a viewer code, when a viewer opens squads, auction and scorecards, then no phone number, email, fee, refund, pending application or top-up cash record appears in the page or the network responses. | BR-ACC-05 |
| AC-ACC-04 | Given the registration URL, when it's opened, then only the application form is available; it shows no auction, squads or scores. | BR-ACC-04 |
| AC-ACC-05 | Given the organizer regenerates the viewer code, when the old code is used, then it's rejected. | BR-ACC-06 |
| AC-ACC-06 | Given the scorer is logged in, when they try to approve a correction, approve a result, record a bid or view payments, then each action is refused. When they propose a correction to an Official result, it's saved as a proposal and nothing changes until the organizer approves. | BR-ACC-03, BR-COR-08 |
| AC-ACC-07 | Given a viewer is on the auction page, when the organizer records a bid, then the viewer sees the new highest bid, the bidding team and the updated purses without refreshing. | BR-ACC-07 |
| AC-ACC-08 | Given the scorer is scoring Match A on one phone, when the same login opens Match A on a second phone and records a ball, then it's blocked: "This match is being scored on another device." | BR-ACC-03a, BR-SCO-15 |
| AC-ACC-09 | Given Match A is live, when the scorer tries to start Match B, then it's blocked: "Finish or suspend Match A first." The organizer can start and score Match B, and those balls are labelled as organizer-entered. | BR-ACC-03a/03b |
| AC-ACC-10 | Given the organizer resets the scorer login during a match, then the old session's next action is refused and the new login continues from the current ball. | BR-ACC-06 |
| AC-ACC-11 | Given a platform admin is signed in, when they try to list or create tournaments or templates, then access is refused (HTTP 403), and signing in lands on `/admin`. | BR-ACC-08 |
| AC-ACC-12 | Given the admin creates an organizer, when the organizer opens the one-time setup link (`/set-password?token=...`) and sets a valid password, then they can sign in without a forced password change, and reusing the link returns HTTP 410 `TOKEN_USED`. | BR-ACC-09 |
| AC-ACC-13 | Given an organizer submits their username on `/forgot-password`, then known and unknown usernames return the same generic 202 response; when the admin approves the pending request on `/admin`, the organizer's open sessions end immediately and the one-time reset link lets them set a new password. | BR-ACC-09, BR-ACC-10 |

## Setup and reuse

| ID | Criterion | Rules |
|----|-----------|-------|
| AC-SET-01 | Given 6 teams of 8, when the organizer changes teams to 8, then the screen immediately shows a required pool of 64 (was 48) and 28 league matches (was 15). | BR-SET-09 |
| AC-SET-02 | Given role limits Batsman 1–2, Bowler 1–2, All-rounder 1–2 with squads of 8, when the organizer saves, then it's blocked: "Role maximums add up to 6, less than the squad size of 8." | BR-SET-03 |
| AC-SET-03 | Given a completed tournament, when the organizer creates a new one from its settings, then the rules are copied and no players, payments, refunds, sales, scores, viewer code or scorer login are copied. | BR-SET-10 |
| AC-SET-04 | Given the auction has started, when the organizer edits team count, format, squad size, purse, prices or top-up terms, then the edit is blocked and the reason is shown. | BR-SET-11a/11b/11c |
| AC-SET-05 | Given the first league result is Official, when the organizer edits points or the tie-breaker order, then the edit is blocked and the reason is shown. Before that point, both can be edited. | BR-SET-11a, C-10, C-12 |

## Registration and payment

| ID | Criterion | Rules |
|----|-----------|-------|
| AC-REG-01 | Given the registration URL, when a helper submits Rahul's details with batting primary and bowling secondary, then the application shows as Submitted for the organizer only. | BR-REG-01/02 |
| AC-REG-02 | Given Rahul's payment is unverified, when the organizer tries to approve him, then approval is blocked: "Verify payment first." | BR-REG-03 |
| AC-REG-03 | Given the organizer confirms Rahul's ₹300 and the request is sent twice, then exactly one ₹300 fee is recorded. | BR-REG-04 |
| AC-REG-04 | Given a helper submitted Rahul's application, when the organizer corrects his phone number, then the change is saved and recorded in the history. | BR-REG-05 |
| AC-REG-05 | Given the registration form, when Rahul's helper takes a photo with the phone camera and submits, then the photo is saved with the application, and the form showed "Your photo will be visible to viewers once you're approved" before submission. | BR-REG-06/07 |
| AC-REG-06 | Given Rahul's application is pending, when a viewer opens any viewer page or the Big screen, then Rahul and his photo don't appear; after approval his photo appears on his auction card. | BR-REG-07 |
| AC-REG-07 | *(Proposed – P-17)* Given photos are optional, when Sameer registers without one, then the form submits and his cards show his initials; given the organizer set photos as required, the form can't be submitted without one and says why. | BR-REG-06 |
| AC-REG-08 | Given an approved player's photo is wrong, when the organizer replaces it, then every viewer page, the Big screen and later exports show the new photo, and the change is in the audit history. | BR-REG-08 |

## Approval and roles

| ID | Criterion | Rules |
|----|-----------|-------|
| AC-APP-01 | Given 47 approved, when the organizer tries to start the auction, then it's blocked: "47 of 48 approved." | BR-APP-02 |
| AC-APP-02 | Given 48 approved, when the organizer approves a 49th player, then it's blocked and the player stays pending. | BR-APP-02 |
| AC-APP-03 | Given a batting-only applicant, when the organizer opens the role choice, then only Batsman is offered. Given a dual-skill applicant, all three roles are offered. | BR-APP-01 |
| AC-APP-04 | Given 46 approved (22 Batsmen, 20 Bowlers, 4 All-rounders), when the organizer approves batting-only Rahul as Batsman, then it's blocked with "The last 2 places must be All-rounders (6 needed, 4 approved)", and Rahul stays pending. | BR-APP-03 |
| AC-APP-05 | Given the same state, when the organizer approves dual-skill Priya as All-rounder, then it succeeds. | BR-APP-03 |
| AC-APP-06 | Given 24 Batsmen approved, when a 25th is approved as Batsman, then it's blocked: "Pool maximum for Batsmen is 24 (6 × 4)." | BR-APP-03 |
| AC-APP-07 | Given Karan is approved, when the organizer assigns him to the "Gold" price group before the auction, then his opening and automatic-sale price become 800; after the auction starts, the group can't be changed. | BR-APP-08, BR-SET-11b |

## Withdrawals and replacements

| ID | Criterion | Rules |
|----|-----------|-------|
| AC-WDR-01 | Given 48 approved, when Sameer is marked Withdrawn before the auction, then the pool shows 47 of 48, the auction can't start, and Sameer's record is still visible with the reason. | BR-WDR-01 |
| AC-WDR-02 | Given the auction is live, when the organizer tries to withdraw a sold player, then it's blocked until the auction ends. | BR-WDR-02 |
| AC-WDR-03 | Given Kings have 3 Batsmen, 4 Bowlers, 1 All-rounder and Batsman Arjun (sold for 1,200) withdraws, when the organizer picks dual-skill Kiran, then Batsman and All-rounder are allowed and Bowler is blocked; Kings' purse history shows +1,200 refunded and −500 charged. | BR-WDR-03 |
| AC-WDR-04 | Given no replacement, when Kings (7 players left) submit a 7-player lineup for an 8-a-side match, then it's accepted and their innings closes at 6 wickets. | BR-WDR-05/06 |
| AC-WDR-05 | Given Kings can field only 6 in an 8-a-side match, when they submit the lineup, then it's rejected and the organizer is directed to record a walkover. | BR-WDR-07 |
| AC-WDR-06 | Given Arjun scored 14 in match 1 and then withdrew, then his match 1 figures remain on the scorecard; his replacement can be picked only for fixtures whose lineup isn't yet locked. | BR-WDR-04 |
| AC-WDR-07 | Given squads of 8 and six-a-side, when Kings lose one player with no replacement (7 left), then a 5-player lineup is rejected ("Kings have 7 available; field 6") and a 6-player lineup is accepted. | BR-WDR-05 |
| AC-WDR-08 | Given 48 active approved players after the auction and Arjun withdrawn, when the organizer approves Kiran as his replacement, then the approval isn't blocked by the pool cap (Arjun no longer counts). | BR-APP-07, BR-WDR-03 |

## Fees and refunds

| ID | Criterion | Rules |
|----|-----------|-------|
| AC-FEE-01 | Given the default policy, when Sameer withdraws before the auction, then a ₹300 refund is proposed; when Arjun withdraws after the sale, then ₹0 is proposed. | BR-FEE-01 |
| AC-FEE-02 | Given the organizer releases unused applicants Ajay and Mohan, then a ₹300 refund is proposed for each. | BR-FEE-01 |
| AC-FEE-03 | Given the organizer records a 50% refund for Arjun with the reason "serious injury", then ₹150 is recorded with the reason. | BR-FEE-02 |
| AC-FEE-04 | Given a refund request is submitted twice, then one refund is recorded. | BR-FEE-03 |

## Auction

| ID | Criterion | Rules |
|----|-----------|-------|
| AC-AUC-01 | Given a player at the default base price of 500, when the opening bid is 450, then it's blocked; when it's 500, it's accepted. | BR-AUC-03 |
| AC-AUC-02 | Given the highest bid is 500, when a bid of 520 is entered, then it's blocked ("next valid bid is 550"); 550 is accepted. | BR-AUC-03 |
| AC-AUC-03 | Given a "Marquee" price group of 1,000, when a Marquee player's opening bid is 900, then it's blocked. | BR-AUC-02/03 |
| AC-AUC-04 | Given Kings have 1,500 points and 3 empty places, when they bid 800, then it's blocked: "Kings would have 700 left but need 2 more players at 500 minimum each (1,000)." | BR-AUC-05 |
| AC-AUC-05 | Given Kings already have 4 Bowlers, when they bid on a Bowler, then it's blocked with the role reason. | BR-AUC-04 |
| AC-AUC-06 | Given a team has exactly enough to fill its remaining places at base price after a bid, when it bids its whole spare purse, then the bid is accepted. | BR-AUC-06 |
| AC-AUC-07 | Given two sessions enter 700 for Kings at the same time, then exactly one bid is recorded, and the other session sees the current state. | BR-AUC-08 |
| AC-AUC-08 | Given "Close player" is triggered twice, then the player is sold once and charged once. | BR-AUC-07 |
| AC-AUC-09 | Given the AC-RND-08 starting state with Karan (Gold, 800) pending, when Titans bid 500 for Sohail, then it's blocked: "Karan (Gold, 800) could then go to no team." Another team's pending player, not Titans' own purse, causes the block. | BR-AUC-05 |
| AC-AUC-10 | Given bids of 650 (Titans) then 700 (Kings) on a player, when the organizer undoes the latest bid before closing, then 650 (Titans) is current again, viewers see the change, and the undo is in the history. After the player is closed, no undo is offered. | BR-AUC-10 |

## Rounds and automatic sales

| ID | Criterion | Rules |
|----|-----------|-------|
| AC-RND-01 | Given Round 1, when a set is active, then players are drawn only from that set until it's finished. | BR-RND-01 |
| AC-RND-02 | Given three sets of 16 where Round 1 sells 14, 16 and 14, when Round 2 starts, then only sets 1 and 3 reopen. The auction ends with 48 sales in six squads of eight, every role limit met and no negative purse. | BR-RND-03/08 |
| AC-RND-03 | Given Round 2 with player A unsold and pending, and Kings and Titans each have one place left, when player B is sold to Kings, then A is automatically assigned to Titans at A's base price, recorded as an automatic sale. | BR-RND-04/06 |
| AC-RND-04 | Given an automatic assignment would fill a place needed by a player in a later set, then that assignment isn't made, and a valid one is used. | BR-RND-07 |
| AC-RND-05 | Given 3 players remain after their Round 2 opportunities and several teams can take them, then the system picks a random allocation that satisfies every squad, role and purse rule, charges each player's base price, and records each as an automatic sale. Running the same state many times in tests produces only valid allocations. | BR-RND-05/06 |
| AC-RND-06 | Given any auction action (bid, block, sale, automatic sale, top-up), then it appears in the auction history with team, amount, actor and time. | BR-AUC-09 |
| AC-RND-07 | Given one player is left after his Round 2 opportunity and only Panthers can take him, then he's assigned to Panthers at his applicable price and the allocation is recorded. | BR-RND-05 |
| AC-RND-08 | **Final four players (worked example).** Given Round 1 sold 44: Strikers and Kings full; Warriors 3/3/1 (Bat/Bowl/AR), 600 left; Panthers 2/2/3, 500; Royals 4/2/1, 700; Titans 2/4/1, 800; unsold Aman (Bat, 500), Dev (Bowl, 500), Sohail (AR, 500), Karan (AR, Gold 800); role limits Bat 2–4, Bowl 2–4, AR 1–3; increment 50. When Round 2 runs: Karan gets no bid (pending); for Sohail, Panthers 500 is blocked (AR maximum), Titans 500 is blocked (Karan could go to no team), Royals 500 and Warriors 550 are valid, and Sohail is sold to Warriors for 550; Karan is then automatically assigned to Titans for 800; for Dev, Panthers 500 is blocked (Aman could then go only to Royals, who have 4 Batsmen) and Royals 500 wins; Aman goes to Panthers for 500 by bid or automatic sale. Then the final squads are Warriors 3/3/2 (50 left), Panthers 3/2/3 (0), Royals 4/3/1 (200), Titans 2/4/2 (0), Strikers and Kings unchanged: 48 sales, every squad 8, every role limit met, no negative purse. | BR-AUC-04/05, BR-RND-03 to 08 |

## Top-ups

| ID | Criterion | Rules |
|----|-----------|-------|
| AC-TOP-01 | Given terms of ₹500 per activation, 1,000 points, maximum 2, when the organizer confirms an activation **for Kings**, then only Kings' purse rises by exactly 1,000, once, even if the request is retried; every other team's purse is unchanged. | BR-TOP-02 |
| AC-TOP-02 | Given 2 activations used across Rounds 1 and 2, when a third is attempted, then it's blocked. | BR-TOP-03 |
| AC-TOP-03 | Given maximum 0, then no top-up control is offered. | BR-TOP-01 |
| AC-TOP-04 | Given a bid was blocked for purse feasibility, when a top-up is confirmed and the bid is re-entered, then it's revalidated against the new purses and existing role and squad limits. | BR-TOP-05 |
| AC-TOP-05 | Given a player's bidding is open, when the organizer tries to activate a top-up, then it's blocked: "Close or pass the current player first." Between players, it's allowed. | BR-TOP-06 |

## Fixtures

| ID | Criterion | Rules |
|----|-----------|-------|
| AC-FIX-01 | Given 6 teams and a single round-robin, then setup generates 15 fixtures in 5 rounds, each team playing once per round, with no missing or duplicate pairing. Double round-robin generates 30. | BR-FIX-02 |
| AC-FIX-02 | Given the organizer edits a fixture, then only date, time and court can be changed; there's no control to add, delete or re-pair. | BR-FIX-01 |
| AC-FIX-03 | Given Top-4 semi-finals and a final table of Strikers, Kings, Warriors, Panthers, Royals, Titans, then SF1 = Strikers v Panthers and SF2 = Kings v Warriors; the final shows "Winner SF1 v Winner SF2" until both are Official. | BR-FIX-03/06 |
| AC-FIX-04 | Given the IPL-style format, then Q1 = Strikers v Kings and Eliminator = Warriors v Panthers; Q2 and the final are filled as results become Official. | BR-FIX-03 |
| AC-FIX-05 | Given one league result is awaiting confirmation, then playoff fixtures aren't filled, and the reason is shown. | BR-FIX-04 |
| AC-FIX-06 | Given 3 teams, then Top-4 and IPL-style can't be selected. | BR-FIX-03 |
| AC-FIX-07 | Given a knockout with 6 teams, then round 1 has 3 matches, round 2 has 1 match and 1 bye, then a final (5 matches), all visible at setup. With 5 teams, the round-1 bye team plays in round 2. With 8 teams, there are no byes. | BR-FIX-05 |

## Lineups and match rules

| ID | Criterion | Rules |
|----|-----------|-------|
| AC-MAT-01 | Given a six-a-side match from squads of 8, then each lineup must contain exactly 6. A lineup of 5 is accepted only when the team has fewer than 6 available players. | BR-MAT-01, BR-WDR-05 |
| AC-MAT-02 | Given pattern 2–1–1 over 4 overs, then Ravi → Aman → Ravi → Dev is accepted and Ravi → Ravi is blocked. | BR-MAT-03/04 |
| AC-MAT-03 | Given 8 overs with a fresh bowler every over, when a 6-player lineup is submitted, then it's rejected: "6 players can't bowl 8 fresh-bowler overs." | BR-MAT-05 |
| AC-MAT-03a | Given 8-a-side, 8 fresh-bowler overs, and a 7-player short-handed lineup, then the lineup is accepted once the short-handed team names which bowler repeats and the batting side confirms; the repeat bowler cannot take the over immediately after their own. | BR-MAT-05a, C-69 |
| AC-MAT-04 | Given a player auctioned as a Batsman is in the lineup, then they can be selected to bowl. | BR-MAT-02 |
| AC-MAT-05 | Given the default last-batter rule and a six-a-side lineup, then the innings closes at 5 wickets. With "last batter plays alone" on, it closes at 6. | BR-MAT-08 |
| AC-MAT-06 | Given a solo batter and pairs-only, then 1 completed run scores 0, 3 score 2, and 1D scores 1. The solo batter stays on strike. | BR-MAT-09 |
| AC-MAT-07 | Given the solo batter at 38/5, then 1D → 39/5; 2D → 41/5; a wide with 1 completed run → 42/5. | BR-MAT-09 |
| AC-MAT-08 | Given lineups are set, when the scorer tries to record the first ball without a toss, then it's blocked: "Record the toss first." | BR-MAT-07 |

## Live scoring

| ID | Criterion | Rules |
|----|-----------|-------|
| AC-SCO-01 | Given the scoring screen, then the controls 1D, 2D, Dot, Box Out, No-ball, Wide and Wicket are present and there's no 6 button. | BR-SCO-01 |
| AC-SCO-02 | Given 20/1 after 2.0 overs, when 1D is recorded, then the score is 21/1 after 2.1 overs and the strike doesn't change. | BR-SCO-02 |
| AC-SCO-03 | Given an ordinary legal ball, when Box Out is recorded, then the striker is out, 0 runs, 1 ball, and the wicket is credited to the bowler. | BR-SCO-03 |
| AC-SCO-04 | Given a no-ball + 2D, then 3 team runs and 0 legal balls are added; with free hit on, the next delivery is a free hit. | BR-SCO-05/06 |
| AC-SCO-05 | Given a free hit is pending, when a wide is bowled, then the free hit carries to the next delivery; only one free hit is pending. | BR-SCO-06 |
| AC-SCO-06 | Given a legal free-hit ball is hit directly out of the box, then 0 runs, 1 ball, striker not out, no wicket, and the free hit is cleared. | BR-SCO-07 |
| AC-SCO-07 | Given a wide, then 1D and 2D are disabled; with 1 completed run, 2 runs are added, 0 balls, and the batters change ends. | BR-SCO-08 |
| AC-SCO-08 | Given an ordinary wide with a stumping, then the striker is out, the wide penalty counts, and the bowler gets the wicket. | BR-SCO-09 |
| AC-SCO-09 | Given 32/2 after 3.4 overs (Rohit on strike, Sameer non-striker, Ravi bowling 0.4-0-5-0), when a wide with 1 completed run and a run-out of Sameer on the second is recorded, then the score is 34/3 after 3.4 overs; wides +2; Ravi 0.4-0-7-0 with no wicket; neither batter is credited with a ball faced; and the scorer must choose the incoming batter and the striker before the next ball. | BR-SCO-10/14/16/17 |
| AC-SCO-10 | Given a wide on a free hit, then run-out is the only dismissal offered, and the free hit carries forward. | BR-SCO-11 |
| AC-SCO-11 | Given the network drops after the scorer taps 1D, when the request is retried, then the ball is recorded once. | BR-SCO-13 |
| AC-SCO-12 | Given a ball is recorded, then viewers see it within about 3 seconds. | NFR |
| AC-SCO-13 | Given a no-ball, when the ball is hit directly out of the box, then the striker stays in, 1 penalty run is added and 0 balls are counted. | BR-SCO-04 |
| AC-SCO-14 | Given the 6th legal ball of an over is recorded, then the batters change ends, and the scorer must pick a different bowler for the next over. | BR-SCO-12, BR-MAT-04 |
| AC-SCO-15 | Given a legal ball that doesn't reach a zone, when the batters complete 1 run, then the striker gets 1 run, the ball counts, and the batters change ends. On a no-ball with 1 completed run, the team gets 2 (penalty + run) and the batter 1. | BR-SCO-02a |
| AC-SCO-19 | Given an ordinary catch, require a fielding-side catcher, count one wicket and one catch, and count caught and bowled as a subset. Exclude voided credits. On an ordinary wide stumping, credit the keeper and retain the wide penalty. | BR-SCO-18 |
| AC-SCO-16 | Given a legal ball with no runs and no wicket, when Dot is recorded, then 1 ball is counted, 0 runs, and the strike doesn't change. | BR-SCO-02 |

## Super Overs

| ID | Criterion | Rules |
|----|-----------|-------|
| AC-SO-01 | Given a tied knockout match where Kings batted second, then the Super Over starts with Kings batting; the nominations (entered by the scorer, proposed A-15) are 3 Kings batters and 1 Strikers bowler from the lineups. | BR-SO-01 |
| AC-SO-02 | Given Kings lose a 2nd wicket on ball 4, then their Super Over ends at 0.4 overs, and Strikers' target is shown. | BR-SO-01 |
| AC-SO-03 | Given "last batter plays alone" is on, then the Super Over still ends at 2 wickets; given a free hit was pending at the end of the match, the first Super Over ball isn't a free hit. | BR-SO-02 |
| AC-SO-04 | Given Super Over 1 is tied at 9, then Super Over 2 can start, and previous Super Over bowlers and dismissed batters can't be selected. | BR-SO-03 |
| AC-SO-05 | Given Qualifier 1 Strikers (1st) v Kings (2nd) with a tied Super Over and play can't continue, then Strikers advance, with the reason shown. | BR-SO-04 |
| AC-SO-06 | Given "Super Over for every tied match", when Warriors 48/4 and Kings 48/4 tie and Kings win the Super Over 11–8, then Kings show W (SO) with 2 points and Warriors L (SO) with 0; neither T column changes; both NRRs use 48 off 5 overs. | BR-SO-05, BR-STD-04 |
| AC-SO-07 | Given the default tie policy, when a league match is tied, then no Super Over is offered and each team gets 1 point. | BR-MAT-10 |

## Interruptions and walkovers

| ID | Criterion | Rules |
|----|-----------|-------|
| AC-INT-01 | Given 5 overs reduced to 4 before the toss, then an innings that closes early counts as 4.0 overs in NRR. | BR-MAT-06, BR-STD-04 |
| AC-INT-02 | Given Kings 30/1 after 2.3 overs chasing 56 and the match is suspended, then viewers see "Suspended"; on resumption, scoring continues from ball 2.4 with the same batters, bowler and any pending free hit. | BR-INT-02 |
| AC-INT-03 | Given that league match is abandoned, then each team gets 1 point and NRR doesn't change. | BR-INT-03 |
| AC-INT-04 | Given semi-final Kings (2nd) v Warriors (3rd) is abandoned, then Kings advance to the final. | BR-INT-03 |
| AC-INT-05 | Given Titans can't field a side, when a walkover is recorded for Royals, then Royals W (WO) 2 points, Titans L (WO) 0, and no NRR or player statistics change. | BR-INT-05 |
| AC-INT-06 | Given both teams are absent from a league match, then each team gets 0 points, the result reads "Abandoned – both absent", and *(Proposed – A-16)* each team's Played rises by 1. | BR-INT-06 |
| AC-INT-07 | Given the toss is recorded, then the walkover action is unavailable. | BR-INT-05 |

## Corrections and official results

| ID | Criterion | Rules |
|----|-----------|-------|
| AC-COR-01 | Given any match stage (live, Super Over, between innings, submitted or Official), when the scorer proposes a correction without a reason, then it can't be sent; with a reason, it's saved with the original entry filled in and has no effect until the organizer approves. | BR-COR-01 |
| AC-COR-02 | Given a pending correction in live Match A, then play stops, new balls are blocked in Match A only, the organizer is alerted, viewers see Match A's current scorecard marked "Correction under review", and Match B continues. | BR-COR-02 |
| AC-COR-03 | Given the organizer approves changing ball 2.3 from 1D to 2D, then the score, batter and bowler figures, and all later totals are recalculated; rejection leaves everything unchanged. Both decisions are recorded. | BR-COR-03 |
| AC-COR-04 | Given the scorer submits the final scorecard, then viewers see "Awaiting organizer confirmation" and the standings don't change until the organizer approves. | BR-COR-04/05 |
| AC-COR-05 | Given Panthers (4th) and Royals (5th) on 6 points: when a missed 2-run wide in Royals v Titans is corrected before any semi-final starts, then Royals move to 4th and SF1 becomes Strikers v Royals; when it's corrected after SF1 has started, then the table and NRR update, Panthers keep their place, and the note "Qualification fixed when playoffs began" is shown. | BR-COR-07 |
| AC-COR-06 | Given the final has started, when SF1 is reopened, then only player statistics can be corrected; the winner is locked with an explanation. | BR-COR-07 |
| AC-COR-07 | Given an Official result is reopened, then viewers see "Under correction" and the table keeps its previous values until re-approval. | BR-COR-06 |
| AC-COR-08 | **Wide run-out, then correction (worked example).** Given AC-SCO-09 has made the score 34/3 (3.4), and play continues 3.5 1D (35/3), 3.6 2D (37/3), 4.1 1D (38/3), when the scorer proposes changing the wide to "Wide, 0 completed runs, run-out of Sameer" with the reason "Out going for the first run", then play stops and ball entry for this match is blocked, viewers see 38/3 (4.1) marked "Correction under review", and the organizer sees score 38→37, wides 2→1, Ravi 7→6 runs, overs and wickets unchanged. On approval the score is 37/3 (4.1), the batters recorded on later balls are unchanged, the request and decision are recorded, and scoring resumes at 4.2. On rejection the score stays 38/3 and the rejection is recorded. | BR-COR-01 to 03 |
| AC-COR-09 | Given a submitted scorecard awaiting confirmation, when the organizer returns it with a reason, then viewers see "Returned for correction", the standings don't change, and the scorer can propose corrections and resubmit. | BR-COR-04a |
| AC-COR-10 | Given a six-a-side innings ended at 4.5 overs by a mistyped 5th wicket, when the organizer approves a correction removing it, then the innings is restored with 4 wickets down after 4.5 overs and the last ball is played. | BR-COR-03a |
| AC-COR-11 | Given an Official league result, when the scorer proposes a correction, then nothing changes until the organizer approves it; on approval the result shows "Under correction" and bracket protection applies (as AC-COR-05). | BR-COR-01, BR-COR-06/07 |
| AC_COR_12_lateBallsVoidedOnlyWithApproval | Given a correction shows the target was reached 2 balls earlier than recorded, when the organizer is prompted to approve voiding those 2 balls and approves, then those balls are removed from the record and all figures recalculate without them; when the organizer declines instead, the correction is not applied and the original record stands. | BR-COR-03b, C-70 |
| AC_COR_13_bowlerBecomesIllegalAfterCorrection | Given a correction changes an earlier over's bowler such that a later over's recorded bowler is now illegal (e.g. two consecutive overs by the same bowler), when the organizer approves voiding the affected later balls, then they are removed and the match returns to the ball before the first voided one for the scorer to continue. | BR-COR-03b, C-70 |
| AC_COR_14_innings1ReopenSuspendsInnings2 | Given innings 2 has 1.3 overs recorded when a correction restores innings 1 (BR-COR-03a), then innings 2's recorded balls are kept but new innings-2 balls are rejected until innings 1 is closed again; once innings 1 is closed, innings 2 scoring resumes from 1.4. | BR-COR-03c, C-71 |
| AC_SCO_18_retriedBallNotDuplicatedOnDrop | Given the network drops right after the scorer submits a ball, when the client retries the same request with its original Idempotency-Key, then the ball is recorded exactly once and the UI clears its "not saved yet" state once the retry succeeds. | BR-SCO-13a, C-73 |

## Standings and NRR

| ID | Criterion | Rules |
|----|-----------|-------|
| AC-STD-01 | Given Strikers 60/3 beat Titans 52/5, Warriors v Kings is tied 48/4 each (default policy), and Panthers v Royals is a no-result, then the table reads Strikers 2, Kings 1, Warriors 1, Panthers 1, Royals 1, Titans 0. | BR-STD-02 |
| AC-STD-02 | Given Strikers (6 points, 3 wins, NRR +0.45) and Kings (6 points, 2 wins, NRR +1.20), with the default order, then Strikers rank higher; with NRR placed before Wins, Kings rank higher. | BR-STD-03 |
| AC-STD-03 | Given Titans close at 40 after 3.2 overs and Strikers chase 41/2 in 4.0 overs (5-over match), then match NRR is Strikers +2.25 and Titans −2.25. | BR-STD-04 |
| AC-STD-04 | Given a double round-robin where Strikers and Kings won one meeting each, then head-to-head is level and the next criterion decides. | BR-STD-03 |
| AC-STD-05 | Given two teams level on every criterion, then they're shown level until the organizer records a draw, which appears in the audit history. | BR-STD-06 |
| AC-STD-06 | Given a standings row, when it's opened, then the per-match runs and overs used for NRR are shown. | BR-STD-05 |

## Big-screen display

| ID | Criterion | Rules |
|----|-----------|-------|
| AC-DSP-01 | Given the auction is in Round 1, Bowlers set, with Karan (Gold, 800) on the block and Kings leading at 950, when the Big screen is opened with the viewer code, then it shows Karan's photo, name, role, set and opening price; 950 – Kings; the last bids; every team's purse, filled places and role counts; and "Round 1 · Bowlers · 9 of 16 left". | BR-DSP-01/02 |
| AC-DSP-02 | Given the Big screen is open, when the organizer closes Karan to Kings at 950, then a "Sold – Kings – 950" banner appears within the live-update target and Kings' purse drops by 950. When the organizer undoes a bid, a "Bid undone" banner appears and the previous bid shows again. | BR-DSP-03 |
| AC-DSP-03 | Given the Big screen is open, when the network responses are inspected, then they contain no contact details, fees, refunds, pending applications or top-up cash records, and the page has no controls that change data. | BR-DSP-01, BR-ACC-05 |
| AC-DSP-04 | Given Round 2 ends with Mohan automatically assigned to Titans at 500, then the Big screen shows "Automatic sale – Titans – 500", and after the auction it cycles through all six squads of 8. | BR-DSP-03/04 |

## Exports and share cards

| ID | Criterion | Rules |
|----|-----------|-------|
| AC-EXP-01 | Given the auction has finished, when the organizer downloads the squads PDF, then it has one section per team with logo; 8 players each with photo (or initials), role, price and "Bid", "Automatic sale" or "Replacement"; purse spent and left; and "As of <date and time>". | BR-EXP-01/05 |
| AC-EXP-02 | Given the same auction, when the organizer downloads the Excel workbook, then it has team-wise squads, a sale log of 48 rows (bid and automatic sales marked, with round), the Round 1 unsold list and each team's purse history including top-ups; Kings' row reconciles as starting purse + top-ups − spent = remaining. | BR-EXP-02 |
| AC-EXP-03 | Given Karan is sold to Kings for 950, then a share card with Karan's photo, name, role, Kings' logo and 950 can be downloaded immediately; Mohan's automatic sale card is marked "Automatic sale". | BR-EXP-03 |
| AC-EXP-04 | Given any export or card, then it contains no phone numbers, fees, refunds, pending applicants or top-up cash amounts. | BR-EXP-04 |
| AC-EXP-05 | Given Arjun withdrew after the auction and Kiran replaced him, when the squads PDF is downloaded again, then Kings show Kiran as "Replacement – 500", Arjun is not listed in the squad, and the date stamp is the new one. | BR-EXP-05 |

## Leaderboards

| ID | Criterion | Rules |
|----|-----------|-------|
| AC-LDR-01 | Given Ravi has 46 runs from 2 Official matches and scores 21 in a third, when the scorer submits the scorecard, then the leaderboard still shows 46; when the organizer approves it as Official, then it shows 67. | BR-LDR-02 |
| AC-LDR-02 | Given Aman's over includes a Box Out, a stumping off a wide and a run-out, then the Most wickets board credits Aman with 2 (the run-out isn't a bowler's wicket). | BR-LDR-01 |
| AC-LDR-03 | Given a league match is decided by a Super Over in which Dev scores 9, then Dev's tournament runs don't include the 9. Given a walkover, no player's figures change. | BR-LDR-03 |
| AC-LDR-04 | Given an Official result is reopened and a 2D credited to Ravi is corrected to Sameer, then the leaderboards keep the previous values while "Under correction" and update when the organizer re-approves. | BR-LDR-02 |
| AC-LDR-05 | *(Proposed – P-18)* Given Ravi and Dev both have 67 runs, Ravi at strike rate 160 and Dev at 140, then Ravi ranks above Dev. | BR-LDR-04 |
| AC-LDR-07 | Preserve fielding credits in the official snapshot. Exclude voided balls, walkovers and Super Overs. Display catches, caught and bowled, stumpings and total dismissals separately from MVP. | BR-LDR-06 |
| AC-LDR-06 | *(Proposed – P-19)* Given default MVP points, Aman scores 12 runs, takes 2 wickets and bowls 3 dot balls in a match, then he earns 12 + 24 + 3 = 39 MVP points; if that's the highest in the match, the scorecard shows him as "Top performer". | BR-LDR-05 |

## Qualification outlook

Example: 6 teams, single round-robin, Top-4 semi-finals. After 12 of 15 matches: Strikers 8, Kings 6, Warriors 4, Panthers 4, Royals 2, Titans 0 (all played 4). Last round: Strikers v Titans, Kings v Panthers, Warriors v Royals.

| ID | Criterion | Rules |
|----|-----------|-------|
| AC-QUA-01 | Given 7 of 15 league results are Official, then no outlook is shown; when the 8th becomes Official, then every team shows an outlook. A result awaiting confirmation doesn't count toward the 8. | BR-QUA-01/06 |
| AC-QUA-02 | Given the example table, then Strikers and Kings show **Qualified**, Titans **Eliminated**, and Warriors, Panthers and Royals **In contention**. | BR-QUA-02/03 |
| AC-QUA-03 | Given the example table, then Warriors show "Win to qualify; if you lose, NRR decides against Royals (and Panthers if they also lose)"; Panthers show "Win to qualify; if you lose, you still qualify unless Royals beat Warriors"; Royals show "Must beat Warriors, then needs NRR". Each of these shows "May come down to NRR". | BR-QUA-04 |
| AC-QUA-04 | Given the example table, when Warriors v Royals is approved as a no-result, then Warriors (5 points) show **Qualified** and Royals **Eliminated**. | BR-QUA-04/06 |
| AC-QUA-05 | Given the Top-2 final format instead, then the cut-off is 2 places, Strikers show **Qualified**, and Kings show **In contention** ("Beat Panthers to qualify; if you lose, NRR may decide"). | BR-QUA-02 |
| AC-QUA-06 | Given the final round leaves Panthers and Royals level on every criterion for 4th, then neither shows Qualified or Eliminated; both show "May need a draw" until the organizer records it. | BR-QUA-05 |
| AC-QUA-07 | *(Proposed – P-20)* Given Royals need NRR to pass Warriors, then Royals' outlook shows the margin needed in their next match for a reference first-innings score, both batting first and chasing. | BR-QUA-07 |


## Captain allocation

- AC-DRAW-01. Reject duplicate owners and invalid slips. Draw six owner, team and captain combinations without repeats. Preserve each revealed step across reloads and wait for confirmation before saving.
- AC-DRAW-02. Reject stale commands, accept safe retries and isolate tournaments. Allow the same owner and captain. A saved captain fills one slot, counts toward role limits, costs one base price and never returns to auction.

- AC-DRAW-03. The organizer can approve one digital team or captain slip by issuing a five-minute QR invitation to the selected owner. It applies only to the current tournament and step. Visiting the link reveals only the owner name and step. Drawing consumes the invitation and advances one step. The organizer still confirms allocation.
