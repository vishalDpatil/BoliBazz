# BoliBazz – Module 5 Low-Level Design: Scoring and Corrections

Version: 0.2 — draft, awaiting owner design approval (step 1 of the module process; no code written yet); ranking engine folded in per C-74
Date: 2026-12-15
Builds on: [11 module 4 LLD](11-module-4-fixtures-and-lineups-lld.md) (`match`, `match_lineup`, `repeat_bowler_team_id`, `lineup_locked_at`, playoff placeholder slots), [09 module 3 LLD](09-module-3-auction-and-squads-lld.md) (`squad_member` — the roster a lineup is drawn from).
Covers rules: BR-MAT-04, 05a, 06 to 10 · BR-SCO-01 to 17, 13a · BR-SO-01 to 05 · BR-INT-01 to 06 · BR-COR-01 to 08, 03b, 03c · BR-ACC-03, 03a, 03b · BR-STD-01 to 06 · BR-FIX-04 · C-14, C-16, C-17, C-18, C-20, C-25, C-32 to C-37, C-40 to C-44, C-70 to C-74.
Acceptance criteria: AC-SCO-01 to 18 · AC-SO-01 to 05 · AC-INT-01 to 04 · AC-COR-01 to 14 · AC-ACC-08 · AC-STD-01 to 06 · AC-FIX-03 to 05.

> **Verification note.** Read: decision log (C-10, C-12 to C-14, C-16 to C-20, C-25, C-32 to C-37, C-40 to C-44, C-70 to C-74), business rules §11–16 (MAT, SCO, SO, INT, COR, STD) and §1 (ACC-03/03a/03b) and BR-FIX-04, the matching acceptance criteria and edge cases (E-18, E-38 to E-42), V008 (`match`, `match_lineup`), `11-module-4-fixtures-and-lineups-lld.md` in full, `app/src/main/java/com/bolibazz/fixtures/` as the closest package precedent. Not read in full: `SquadMemberRepository`/`AuctionBidRepository` internals (assumed reusable only for the `squad_member` read already used by module 4's `LineupService.eligiblePlayers` — no new coupling needed). **Out of scope, deliberately:** the qualification outlook (BR-QUA-*, "Qualified/Eliminated/In contention" scenario enumeration over remaining fixtures) is a materially heavier engine than points/NRR/tie-breakers and playoff-placeholder filling, and C-74 doesn't name it — it stays Module 6 scope as the development plan already had it, fed by this module's standings output.

---

## A. Scope: what ships now vs deferred

**Ships in module 5**

1. Toss recording (BR-MAT-07, Proposed A-05) and match start, once a fixture's lineup is locked (`match.lineup_locked_at` from module 4).
2. Ball-by-ball scoring (BR-SCO-01 to 17, 13a): the scorer screen's seven controls (1D, 2D, Dot, Box Out, No-ball, Wide, Wicket), running, free hit, wide/no-ball combinations, end changes, player figures, the 32/2→34/3 worked example (BR-SCO-14/AC-SCO-15), and the retry/Idempotency-Key behaviour from C-73 (BR-SCO-13a).
3. Innings and match lifecycle (BR-MAT-08, 09, 10): innings end conditions, solo-last-batter strike rule, pairs-only run counting *(config)*, tie policy *(config)* routing to Super Over or a shared point.
4. The C-69/BR-MAT-05a live mechanic module 4 deferred (P-50): before the over `match.repeat_bowler_team_id` needs, the scorer must get the batting side's organizer/captain confirmation before recording that over; declining converts the match to a walkover (BR-WDR-07, reusing module 4's `FixtureService.recordWalkover`).
5. Interruptions (BR-INT-01, 02, 04): suspend and resume a live match from the same ball/batters/bowler/free-hit state; no target revision (DLS out of scope).
6. Super Overs (BR-SO-01 to 05): nominated batters/bowler per team, repeat-Super-Over-until-decided, eligibility carry rules (no repeat bowler, no return for a dismissed batter) across an unbounded chain of Super Overs for one match.
7. Corrections and official results (BR-COR-01 to 08, 03b, 03c): propose-any-delivery, pause-and-block-new-balls while pending, approve/reject with recalculation, scorecard submission → organizer confirm/return, reopening an Official result, and the two newly-confirmed knock-on cases:
   - **C-70 (BR-COR-03b):** a correction shows the innings ended earlier (target already reached, or the last wicket fell sooner) or makes a later over's bowler illegal — later balls are voided, but only with a separate explicit organizer approval of the voiding itself, distinct from approving the correction's own content.
   - **C-71 (BR-COR-03c):** a correction restores innings 1 (BR-COR-03a) while innings 2 is already under way — innings 2 keeps its recorded balls but is suspended (new innings-2 balls rejected) until innings 1 is completed and closed again, then innings 2 resumes where it left off.
8. Bracket protection on an Official result's correction (BR-COR-07) reuses module 4's `advanceWinner`; this module calls it again when a knockout/playoff result is confirmed or re-approved, the same way module 4 calls it from a walkover.
9. **Points, NRR, tie-breakers and playoff-placeholder filling (C-74, closes P-49):** a pure-Java `StandingsEngine` (BR-STD-01 to 06, BR-FIX-04) runs as part of the Official-result pipeline — see B.3/B.4/B.8 below. Module 6 reads this module's output for its viewer/standings/leaderboard screens; it does not build a second ranking engine.
10. Viewer-facing live scorecard, ball history, and status strings ("Correction under review", "Awaiting organizer confirmation", "Returned for correction", "Under correction", "Suspended").
11. Screens: scorer live-scoring screen, toss/suspend/Super-Over setup dialogs, organizer correction review + result confirm/return, viewer live scorecard and ball history.

**Deferred**

| ID | Deferred item | Why | Goes to |
|----|---------------|-----|---------|
| **P-56** | Exports and share cards for scorecards/results (BR-EXP-*) | Out of this module's scope per the development plan (module 6: "exports"). | Module 6 |
| **P-57** | Target revision / DLS for rain-shortened overs | Explicitly out of MVP scope (BR-INT-01). | Future scope, not on the roadmap |
| **BR-QUA-\*** | Qualification outlook ("Qualified/Eliminated/In contention", scenario enumeration over remaining fixtures) | A materially heavier engine than BR-STD's points/NRR/tie-breakers; C-74 only moved the standings engine into this module, not the outlook. It consumes this module's standings output. | Module 6, per the existing development plan |

This module ships **with** the ranking engine (C-74): an Official result, a reopened-and-re-approved result, an abandonment or a walkover all recalculate the league table and NRR, and fill any playoff placeholder whose qualifying matches are now all Official — see B.3 (`StandingsEngine`) and B.4/B.8.

---

## B. Low-level design

### B.1 Design decisions (technical, for the owner's review, not blocking)

| # | Decision | Why |
|---|----------|-----|
| **P-58** | **One `delivery` row per legal or illegal ball, across every innings and every Super Over of a match**, distinguished by an `innings` column (`1`, `2`, `SO1`, `SO2`, `SO3`, …). No separate Super Over table. | A Super Over is "match box-cricket scoring" (BR-SO-02) on a smaller scale — reusing the same row shape means one recalculation path, one correction path, one history query, instead of two parallel scoring engines. |
| **P-59** | **Corrections are proposals against a `delivery_id`, stored as a full before/after snapshot (JSON), never an in-place edit.** Approval replays from the correction point forward using the *existing* later deliveries' recorded players (BR-COR-03's "keeps the batters and bowlers recorded on later balls") plus the corrected delivery. | Keeps "original entry filled in by the app" (BR-COR-01) and the audit trail (BR-COR-03's "request and decision are recorded") as data, not derived from diffing live state — same approach module 1–4 already use for `Audit.record(...)`, just richer because recalculation (not merely logging) depends on it. |
| **P-60** | **Voiding later balls (C-70/BR-COR-03b) is a second, separate approval step, not folded into the correction's own approve/reject.** The organizer first approves/rejects the correction's content; only if approving it would invalidate later balls does a second prompt ask to approve voiding them specifically. | The two decisions are logically different (BR-COR-03b says voiding "requires explicit organizer approval... before the correction is applied" — it is conditional on what the correction turns out to imply, which the organizer can't know until they've seen the correction). A single combined approval would hide what's actually being agreed to. |
| **P-61** | **Innings-2 suspension (C-71/BR-COR-03c) is a `match.status = 'INNINGS2_SUSPENDED'` state, not a boolean flag.** New deliveries for innings 2 are rejected by the same status check the scoring endpoint already needs for `LIVE` vs `SUSPENDED` vs `AWAITING_CONFIRMATION`. | One status enum covers every "can this match accept a new ball right now" question (BR-COR-02's live-match block is the same shape), instead of a side flag the scoring endpoint has to remember to also check. |
| **P-62** | **Idempotency-Key for ball submission (C-73/BR-SCO-13a) is the existing tournament-wide idempotency table (`V003__audit_idempotency.sql`), not a new per-match sequence.** The client generates one UUID per scoring attempt and resends it unchanged on retry; `BR-SCO-15`'s ball-number check is a second, independent guard against a stale screen, not a substitute for idempotency. | Reuses `IdempotencyRepository` exactly as AGENTS rule 7 and modules 2–4 already do for creates; no new infrastructure. |
| **P-63** | **The bowling-pattern "who bowled last over" and "who still can bowl" checks are pure functions over the match's own `delivery` rows, not new stored state.** `OverHistory.lastOver(deliveries)` / `BowlerEligibility.canBowl(bowlerId, deliveries, pattern)`. | Same pure-Java style as module 4's `BowlingPatternChecker`; the source of truth (deliveries) already exists once scoring starts, so no bowler-count column needs to be kept in sync. |

### B.2 Data model: `V009__scoring_and_corrections.sql`

Same isolation pattern as V002–V008: `tournament_id` on every row, composite `UNIQUE (id, tournament_id)` where referenced, composite FKs to `match (id, tournament_id)`, cascade on tournament delete.

**`delivery`**

| Column | Type | Notes |
|---|---|---|
| id | uuid PK | |
| tournament_id | uuid | |
| match_id | uuid | Composite FK → `match (id, tournament_id)` |
| innings | text | `1` / `2` / `SO1` / `SO2` / … (P-58) |
| over_number | int | 1-based |
| ball_in_over | int | Legal balls only (1..pattern length); illegal balls (wide/no-ball) keep the previous `ball_in_over` |
| sequence | int | Strictly increasing per `(match_id, innings)`, legal or not — the one true ordering for history/recalculation, since `over_number`/`ball_in_over` alone don't order illegal balls within the same slot |
| bowler_squad_member_id, striker_squad_member_id, non_striker_squad_member_id | uuid null | Composite FK → `squad_member`. `non_striker` null only for a solo last batter (BR-MAT-09) |
| outcome | text | `ONE`, `TWO`, `DOT`, `BOX_OUT`, `NO_BALL`, `WIDE`, `WICKET` composed with the above — stored as the scorer's actual control press plus derived fields below, not re-derived from free text |
| runs_batter, runs_extra | int | Split so BR-SCO-17's figure rules (extras not credited to the batter; wide/no-ball penalties charged to the bowler) are a straight sum, not a parse |
| is_legal | boolean | False for wide/no-ball |
| free_hit | boolean | True if this ball was a free hit (BR-SCO-06/07) |
| dismissed_squad_member_id | uuid null | Composite FK → `squad_member` |
| dismissal_type | text null | `BOX_OUT` / `RUN_OUT` / `STUMPED_WIDE` (BR-SCO-09) |
| repeat_bowler_confirmed | boolean, default false | Set once per over when C-69's batting-side confirmation (item A.4) is recorded; read by `BowlerEligibility` instead of re-asking every ball of that over |
| voided | boolean, default false | Set by a C-70/BR-COR-03b approved void (P-59/P-60) — kept, not deleted, so the correction's audit trail stays complete |
| created_at | timestamptz | |

Constraints: `UNIQUE (id, tournament_id)`. `UNIQUE (match_id, innings, sequence)`.

**`correction_request`**

| Column | Type | Notes |
|---|---|---|
| id | uuid PK | |
| tournament_id | uuid | |
| match_id | uuid | Composite FK → `match (id, tournament_id)` |
| delivery_id | uuid | Composite FK → `delivery (id, tournament_id)` — the ball being corrected |
| original_snapshot | jsonb | The delivery's fields at proposal time (BR-COR-01's "original entry, filled in by the app") |
| proposed_change | jsonb | Scorer's proposed fields |
| reason | text | Required (BR-COR-01) |
| proposed_by | text | `SCORER` or `ORGANIZER` (BR-ACC-03b: organizer-entered balls use the same record) |
| status | text | `PENDING` / `APPROVED` / `REJECTED` |
| requires_void_approval | boolean, default false | Set by the service once it detects the correction implies C-70 (P-60) |
| void_approved | boolean null | Null until the organizer answers the second prompt; irrelevant if `requires_void_approval = false` |
| decided_by, decided_at | uuid null, timestamptz null | Organizer who approved/rejected |
| created_at | timestamptz | |

Constraints: `UNIQUE (id, tournament_id)`. A partial index `WHERE status = 'PENDING'` (at most one open correction per match in practice, enforced in the service per BR-COR-02 rather than the database, since "one at a time" is a live-play rule, not a hard uniqueness constraint the data itself needs).

**`super_over`**

| Column | Type | Notes |
|---|---|---|
| id | uuid PK | |
| tournament_id | uuid | |
| match_id | uuid | Composite FK → `match (id, tournament_id)` |
| round_number | int | 1, 2, 3, … (BR-SO-03's "further Super Overs until there's a winner") |
| team_a_batters, team_b_batters | jsonb | 3 nominated `squad_member_id`s per team (BR-SO-01) |
| team_a_bowler, team_b_bowler | uuid, uuid | Composite FK → `squad_member` each |
| winner_team_id | uuid null | Set once this round decides it |

Constraints: `UNIQUE (id, tournament_id)`. `UNIQUE (match_id, round_number)`. Eligibility across rounds (BR-SO-03: no repeat bowler, no return for a dismissed batter) is a service-layer check over every prior round's row for that match, not a database constraint.

**`match` additions** (new migration, same drop-and-re-add CHECK pattern module 4 flagged for this exact column — see 11-module-4 §B.2's note on `status`):

| Column | Type | Notes |
|---|---|---|
| status | text (CHECK extended) | Adds `LIVE`, `SUSPENDED`, `INNINGS2_SUSPENDED`, `AWAITING_CONFIRMATION`, `RETURNED`, `OFFICIAL`, `UNDER_CORRECTION`, `SUPER_OVER` to module 4's `SCHEDULED` / `LINEUPS_SET` / `WALKOVER` / `ABANDONED_BOTH_ABSENT` |
| toss_won_by_team_id, toss_decision | uuid null, text null | BR-MAT-07 |
| current_innings | text null | Mirrors `delivery.innings` for "what should the next ball be filed under" (also the field `INNINGS2_SUSPENDED` blocks against) |
| free_hit_pending | boolean, default false | Mirrors live free-hit state so a suspend/resume (BR-INT-02) restores it without replaying every ball |
| tie_resolution | text null | `SUPER_OVER` / `SHARED_POINT` / `HIGHER_SEED` / `RANDOM_DRAW` (BR-SO-04) once decided |

No alterations to `match_lineup` or `squad_member`.

### B.3 Rules engine: package `com.bolibazz.scoring.rules`

Pure Java, no Spring, no SQL — same convention as `RulesValidator`, `AllocationSolver`, module 4's `BowlingPatternChecker`.

**`DeliveryOutcome`** (BR-SCO-01 to 11) — a pure function from `(control, runsIfAny, dismissalIfAny, freeHitActive)` to the full set of derived fields: legal/illegal, team runs, batter runs, extra runs, strike-change, free-hit transition, wicket credit. Encodes the control × extra-type matrix the brief spells out ball-by-ball (no-ball + 1D = 2 team runs, wide + stumped = wicket to bowler, wide on a free hit allows only run-out, etc.) as one table-driven switch, not scattered `if`s in the service.

- Self-check: table-driven tests for every combination named in BR-SCO-03 to 11, plus the worked example BR-SCO-14/AC-SCO-15 (32/2 → 34/3) and AC-SCO-13 (no-ball direct-hit-out-of-box keeps striker in).

**`OverHistory` / `BowlerEligibility`** (BR-MAT-02, 04, 05a / C-69, P-63)

- `lastOver(deliveries)`: the bowler of the most recent completed over, for the "no consecutive overs" check.
- `canBowl(bowlerId, deliveries, pattern)`: false only if `bowlerId == lastOver(deliveries)`, true otherwise — any lineup player may bowl (BR-MAT-02), including the one BR-MAT-05a names as the repeat bowler, as long as it isn't back-to-back.
- `repeatBowlerOverNeedsConfirmation(matchId, overNumber)`: true for the specific over `match.repeat_bowler_team_id`'s shortfall requires, read from module 4's flag; the scoring endpoint consults this before accepting that over's first ball (A.4).

**`InningsCompletion`** (BR-MAT-08, 09)

- `isInningsOver(deliveries, oversLimit, target, lastBatterPlaysAlone)`: overs complete, target reached, or wicket-count rule (all-out, or all-but-one with the default "single batter retires" rule).
- `nextBatterOnStrike(...)`: enforces BR-MAT-09's solo-last-batter-always-on-strike.

**`RunCounting`** (BR-MAT-09, C-25) — `(completedRuns, pairsOnlyConfig) → scoredRuns`; applies only to physically completed running runs, never to 1D/2D awards or penalties (already separated by `runs_batter`/`runs_extra` in P-58's schema).

**`SuperOverEligibility`** (BR-SO-03) — `canBowl(squadMemberId, priorRounds)` / `canBat(squadMemberId, priorRounds)` over every earlier `super_over` round for the match.

**`TieResolver`** (BR-SO-04, BR-MAT-10) — `resolve(tiePolicyConfig, matchStage, canPlayFurther) → SUPER_OVER | SHARED_POINT | HIGHER_SEED | RANDOM_DRAW`.

**`StandingsEngine`** (BR-STD-01 to 06, BR-FIX-04 / C-10, C-12, C-13, C-74)

- `table(matchResults: List<OfficialMatchResult>, pointsConfig, tieBreakerOrder) → List<TeamStandingsRow>`: a pure fold over every Official (or abandoned/walkover) match's result row — `OfficialMatchResult` is exactly the per-team `(runs, overs, outcome)` pair `CorrectionImpact.recalculate`'s `MatchFigures` already produces, no new ball-level read. Super Over, no-result and walkover matches are excluded from NRR (BR-STD-04) but counted for Played/points. Ranking applies BR-STD-03's configured criterion order, each applied only among teams still level, ending in "level" (not a guess) when every criterion ties (BR-STD-06).
- `fillPlayoffPlaceholders(table, playoffFormat) → Map<matchId, teamId>`: pure function from a standings table to the real team IDs for "1st place v 4th place"-style slots (BR-FIX-04), reusing module 4's `PlayoffShapeGenerator` shape definitions — only called once every league match is Official (checked by the service, not this pure function).
- Self-check: AC-STD-01 to 06 (points table, tie-breaker reordering, NRR worked example, head-to-head, level-teams, per-match NRR detail) and AC-FIX-03/04/05 (Top-4/IPL placeholder filling, blocked while a league result is pending).

**`CorrectionImpact`** (BR-COR-03, 03a, 03b, 03c / C-70, C-71, P-59)

- `classify(originalDeliveries, correctedDelivery) → NO_DOWNSTREAM_EFFECT | INNINGS_RESTORED | LATER_BALLS_NOW_INVALID | BOWLER_NOW_ILLEGAL`, by replaying `InningsCompletion`/`BowlerEligibility` from the correction point with the one delivery changed. Drives which approval prompt(s) the service shows (P-60).
- `recalculate(deliveries) → MatchFigures` (team score per innings, batter/bowler figures, free-hit state) — a pure fold over non-voided deliveries in `sequence` order; the one function both the live scoring screen and a correction's "preview the effect" call use (AGENTS rule 4: preview and save share code).
- Self-check: the worked example AC-COR-08 (wide run-out correction, 38/3→37/3 with the stated figure deltas); AC_COR_12/13 (void-with-approval, declined-leaves-unchanged); AC_COR_14 (innings-2 kept-but-suspended).

### B.4 Service layer: package `com.bolibazz.scoring`

**`ScoringService`**

- `startMatch(matchId)`: requires `match.status = 'LINEUPS_SET'`; records toss (BR-MAT-07); sets `status = 'LIVE'`, `current_innings = '1'`.
- `recordBall(matchId, idempotencyKey, ballNumber, control, …)`:
  1. `TournamentService.ownedForUpdate` (scorer or organizer — BR-ACC-03b) — 404, never 403.
  2. Status guard: `LIVE` only for the innings named in `current_innings`; `INNINGS2_SUSPENDED` rejects an innings-2 ball with a specific message pointing at the open innings-1 correction (C-71).
  3. Idempotency check against `ballNumber`/`idempotencyKey` (BR-SCO-13/15, P-62) — a retried identical request returns the already-recorded result; a stale `ballNumber` from an out-of-date screen is rejected and the client is told to refresh.
  4. If `OverHistory.repeatBowlerOverNeedsConfirmation(...)` and this is the over's first ball and no confirmation is recorded yet: reject with `REPEAT_BOWLER_CONFIRMATION_REQUIRED` until `confirmRepeatBowler` (below) is called.
  5. `DeliveryOutcome` → insert `delivery` row with next `sequence`.
  6. `InningsCompletion`/end-of-over logic may flip `current_innings`, trigger a tie-resolution prompt, or (last ball of the match) move to `AWAITING_CONFIRMATION`... actually scoring moves to `AWAITING_CONFIRMATION` only once the scorer submits (BR-COR-04), not automatically — the service stops at `status = 'LIVE'` with innings complete and waits for `submitScorecard`.
- `confirmRepeatBowler(matchId, overNumber, confirmedByBattingSide: boolean)`: true sets `delivery.repeat_bowler_confirmed` for that over's upcoming balls; false calls `FixtureService.recordWalkover` (reusing module 4, BR-WDR-07).
- `suspend(matchId, reason)` / `resume(matchId)`: `status ⇄ SUSPENDED`, no change to `current_innings`/batters/bowler/`free_hit_pending` (BR-INT-02).
- `abandon(matchId, reason)`: `status = 'OFFICIAL'` directly (BR-INT-03 — abandonment *is* the approval), then runs `StandingsService.onResultOfficial(matchId)` (below) per BR-INT-03's point/NRR-exclusion rule, same as module 4's walkover.
- `submitScorecard(matchId)`: requires no `PENDING` `correction_request`; `status = 'AWAITING_CONFIRMATION'`.
- `returnScorecard(matchId, reason)`: organizer-only; `status = 'RETURNED'`; scorer proposes corrections and resubmits (BR-COR-04a).
- `confirmResult(matchId)`: organizer-only; `status = 'OFFICIAL'`; if `match.stage IN ('KNOCKOUT','PLAYOFF')`, calls module 4's `FixtureService.advanceWinner` (A.8); either way, calls `StandingsService.onResultOfficial(matchId)`.

**`StandingsService`** (new, wraps `StandingsEngine` with the tournament's config and persistence — no new table, see B.2a)

- `onResultOfficial(matchId)`: re-reads every Official/abandoned/walkover match's `MatchFigures` for the tournament, calls `StandingsEngine.table(...)`, then `fillPlayoffPlaceholders(...)` and writes any newly-resolved slot's real `team_id` onto the placeholder `match` row via module 4's existing placeholder-fill path (P-53's `home_team_id`/`away_team_id`, left `NULL` until now). Called from `confirmResult`, `abandon`, and from `CorrectionService.decide`/`reopenOfficialResult` whenever a re-approval changes a result that's part of the league stage (BR-COR-07's "qualification fixed once playoffs began" still governs whether a placeholder already filled may change).
- `table(tournamentId) → List<TeamStandingsRow>`: read-only, for the organizer's and viewer's standings screen (Module 6 reads this; this module doesn't ship that screen, see A item 9).
- Computed on read from existing `match`/`delivery` data each call — no standings cache table, consistent with the project's preference for the simplest thing that works; revisit only if load-testing (module 7, C-63's 800-player/992-match maximum) shows it's too slow.

**`SuperOverService`**

- `start(matchId)`: requires the match tied and `TieResolver` picked `SUPER_OVER`; creates `super_over` round 1; nominations per BR-SO-01, checked against `SuperOverEligibility` for round ≥ 2.
- Scoring a Super Over reuses `ScoringService.recordBall` with `innings = 'SOn'` — no separate ball-entry endpoint (P-58).
- `recordOutcome(matchId, roundNumber)`: if tied again, opens the next round (BR-SO-03); else sets `winner_team_id` and routes into `confirmResult`.

**`CorrectionService`**

- `propose(matchId, deliveryId, proposedChange, reason, proposedBy)`: blocks a second `PENDING` request for the match (BR-COR-02); sets `match.status = 'UNDER_CORRECTION'`... actually per BR-COR-02 play stops without necessarily changing the *result* status — for a live match this is a `status` transition to a correction-pending sub-state; for an already-Official result (BR-COR-06) it's "Under correction" shown to viewers while the table keeps prior values. Both are modeled as `correction_request.status = 'PENDING'` gating the relevant read (`FixtureViewService`/new `ScoringViewService` show "Correction under review" / "Under correction" whenever a `PENDING` row exists for that match), rather than two different match-status values — one flag, read differently depending on the match's own lifecycle stage.
- `decide(correctionId, approve: boolean, approveVoid: boolean | null)`:
  1. `CorrectionImpact.classify(...)`.
  2. If `approve = false`: `status = 'REJECTED'`, nothing recalculated (BR-COR-03's "original stays").
  3. If `approve = true` and classification is `LATER_BALLS_NOW_INVALID` or `BOWLER_NOW_ILLEGAL`: requires `requires_void_approval = true` to have been surfaced already and `approveVoid` to be non-null — `approveVoid = false` applies nothing (P-60, C-70); `true` voids the later `delivery` rows and recalculates from the correction point.
  4. If classification is `INNINGS_RESTORED` and innings 2 already has rows: sets `match.status = 'INNINGS2_SUSPENDED'` instead of resuming innings 1 directly into live play, until innings 1 is itself completed and closed again (C-71, P-61) — tracked by requiring a later `closeInnings1Again` call (same `submitScorecard`-style gate, scoped to one innings) before `INNINGS2_SUSPENDED` clears.
  4. Otherwise: recalculates via `CorrectionImpact.recalculate` and resumes scoring/viewer visibility.
  5. Every decision writes an `Audit.record(...)` entry (BR-COR-03's "request and decision are recorded").
- `reopenOfficialResult(matchId, reason)`: organizer-only direct action (BR-COR-06, no scorer proposal needed) — `status = 'UNDER_CORRECTION'`; same `decide` path once a correction is proposed against it; bracket protection (BR-COR-07) is module 4's existing `advanceWinner`/placeholder logic, called again only if the winner itself changes and the next-round fixture hasn't started.

**`ScoringViewService`**

- Organizer/scorer: full state — current ball, both batters, bowler, free-hit flag, pending correction detail, scorecard, ball history.
- Public (viewer code): live scorecard, ball history, result, status strings from B.4 above, through an explicit allow-list record (AGENTS rule 3) — no scorer-identity field beyond "Scorer" vs "Organizer" label already implied by BR-ACC-03b, nothing else private exists at this layer.

### B.5 REST endpoints

Organizer/scorer base path: `/api/v1/tournaments/{tid}/matches/{matchId}/scoring`. Writes need CSRF; `recordBall` needs `Idempotency-Key`; every write needing optimistic concurrency uses `If-Match: <match.version>`.

| Method and path | Body → result | Errors |
|---|---|---|
| `POST /toss` | `{wonByTeamId, decision}` → `MatchScoringView` | 409 if not `LINEUPS_SET` |
| `POST /balls` | `{ballNumber, control, runs?, dismissal?, dismissedSquadMemberId?, strikerAfter?, nonStrikerAfter?}` (header `Idempotency-Key`) → `MatchScoringView` | 422 `STALE_BALL_NUMBER`, `REPEAT_BOWLER_CONFIRMATION_REQUIRED`, `INNINGS2_SUSPENDED`; 409 `STALE_MATCH`, `SUPER_OVER_NOMINATION_REQUIRED` |
| `POST /end-innings` | `{}` (manual fallback to end innings `1`, `2`, or `SO<n>`) → `MatchScoringView` | 409 `MATCH_NOT_LIVE`, `INVALID_INNINGS_TRANSITION`, `STALE_MATCH` |
| `POST /close-innings-1` | `{}` (C-71 recovery: close restored innings 1 and resume innings 2) → `MatchScoringView` | 409 `NOT_INNINGS2_SUSPENDED`, `CORRECTION_PENDING`, `STALE_MATCH` |
| `POST /repeat-bowler-confirmation` | `{overNumber, confirmed: boolean}` → `MatchScoringView` (declined → walkover, same shape as module 4's walkover response) | — |
| `POST /suspend` \| `/resume` | `{reason?}` → `MatchScoringView` | 409 (wrong status) |
| `POST /abandon` | `{reason}` → `MatchScoringView` | — |
| `POST /super-over/start` | `{teamABatters:[uuid×3], teamABowler, teamBBatters:[uuid×3], teamBBowler}` → `MatchScoringView` | 422 `SUPER_OVER_PLAYER_INELIGIBLE` |
| `POST /super-over/outcome` | `{roundNumber, winnerTeamId?, tiedAgain}` → `MatchScoringView` | 404 `SUPER_OVER_ROUND_NOT_FOUND` |
| `POST /submit` | → `MatchScoringView` | 409 `CORRECTION_PENDING` |
| `POST /return` (organizer) | `{reason}` → `MatchScoringView` | — |
| `POST /confirm` (organizer) | → `MatchScoringView` | — |
| `POST /corrections` | `{deliveryId, proposedChange, reason}` → `CorrectionRequestView` | 409 `CORRECTION_ALREADY_PENDING` |
| `POST /corrections/{id}/decide` | `{approve: boolean, approveVoid?: boolean}` → `MatchScoringView` plus `{requiresVoidApproval, classification}` on a first call that still needs `approveVoid` | 422 `VOID_APPROVAL_REQUIRED` |
| `POST /reopen` (organizer, Official results only) | `{reason}` → `MatchScoringView` | 409 (not Official) |
| `POST /reopen/winner` (organizer, `UNDER_CORRECTION`) | `{newWinnerTeamId}` → `MatchScoringView` | 409 `NOT_UNDER_CORRECTION` |
| `GET /` | → `MatchScoringView {status, currentInnings, battingTeam, score, overs, striker, nonStriker, bowler, freeHitPending, pendingCorrection?, version}` | — |
| `GET /deliveries` | → `[DeliveryView]` (full ball history, `voided` flag shown) | — |
| `GET /api/v1/tournaments/{tid}/standings` | → `[TeamStandingsRow]` (BR-STD-01 columns) | — |

Viewer: `GET /api/v1/viewer/{code}/matches/{matchId}/scoring` → public `MatchScoringView` + `/deliveries` (same shapes, allow-listed per B.4); `GET /api/v1/viewer/{code}/standings` → public `[TeamStandingsRow]` (BR-STD columns only — no contact/fee/purse fields exist in that row to begin with).

Watch for OpenAPI name collisions (per modules 2–4's experience): prefix new DTOs `Scoring…` / `Delivery…` / `Correction…` / `SuperOver…`.

### B.6 Screens (`web/src/features/scoring/`)

| # | Screen | Key behaviour |
|---|--------|---------------|
| S27 | Scorer live-scoring screen | Toss entry; the 7-control pad (1D, 2D, Dot, Box Out, No-ball, Wide, Wicket); running-runs prompt when applicable; free-hit banner; repeat-bowler confirmation prompt (C-69) blocking the over's first ball until answered; suspend/resume; submit scorecard |
| S28 | Super Over setup + scoring dialog | Nominate 3 batters + 1 bowler per team (round 1) or per eligible subset (round ≥ 2); reuses S27's pad for the over itself |
| S29 | Organizer correction review | Pending correction detail (original vs proposed, reason); approve/reject; a second, visually distinct prompt for void approval (C-70) when `requiresVoidApproval` is set; return/confirm scorecard actions; reopen an Official result |
| S30 | Viewer live scorecard + ball history (`/v/{code}/matches/{matchId}`) | Read-only version of S27's state plus full ball-by-ball history; status banner for every lifecycle string in B.4 |

### B.7 Tests (TestNG, P-38 convention; names contain the AC IDs)

| Level | What |
|---|---|
| Unit | `DeliveryOutcomeTest` (AC-SCO-01 to 15, every control × extra combination, the 32/2→34/3 worked example), `OverHistoryTest`/`BowlerEligibilityTest` (AC-MAT-04, AC-MAT-03a's live confirmation gate), `InningsCompletionTest`/`RunCountingTest` (AC-MAT-08/09, pairs-only config), `SuperOverEligibilityTest` (AC-SO-03), `TieResolverTest` (AC-SO-04/05, AC-MAT-10), `CorrectionImpactTest` (AC-COR-08 worked example, AC_COR_12/13/14), `StandingsEngineTest` (AC-STD-01 to 06, AC-FIX-03/04/05) |
| Integration | `LiveScoringIT` (toss → balls → over change → innings change → submit, idempotent retry per AC_SCO_18, stale-ball-number rejection), `RepeatBowlerConfirmationIT` (confirm vs decline-to-walkover), `SuspendResumeIT`, `SuperOverIT` (tie → Super Over → tied again → second Super Over → winner), `CorrectionIT` (propose → pause → approve/reject, void-approval path, innings-2-suspended path), `ReopenOfficialResultIT` (BR-COR-06/07, bracket protection via module 4's `advanceWinner`), isolation (another organizer's match ID → 404) |
| Privacy | `PublicScoringPrivacyIT` (live scorecard/history expose nothing beyond the allow-list) |
| API / Bruno / E2E | Bruno scoring leg; Playwright: full match (toss → both innings → submit → confirm Official), a short-handed repeat-bowler over confirmed live, a correction that voids later balls with approval, a tied knockout match through two Super Overs |

---

Not verified: whether `CorrectionService.propose`'s "one pending correction per match" guard needs an explicit database-level partial unique index beyond the one noted in B.2, or whether the service check alone (same pattern as module 4's lock checks) is sufficient — deferred to implementation, not a design blocker. Not written: the exact wire shape of `MatchFigures` (batter/bowler figure aggregation) and `TeamStandingsRow` — sketched in B.3/B.4 at the level prior LLDs specify DTOs, full field list to follow once coding starts, same as module 4 left `MatchView`'s exact JSON open until implementation.

**P-49 is resolved (C-74, 2026-12-15):** the points/tie-breaker/NRR ranking engine ships in this module, designed in B.3 (`StandingsEngine`) and B.4 (`StandingsService`), computed on read with no new table. No open sequencing question remains for this module; the qualification outlook (BR-QUA-*) stays Module 6 scope as noted in A's deferred table.
