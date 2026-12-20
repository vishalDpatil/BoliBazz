# BoliBazz – Module 4 Low-Level Design: Fixtures and Lineups

Version: 0.1 — draft, awaiting owner design approval (step 1 of the module process; no code written yet)
Date: 2026-12-14
Builds on: [04 module 1 LLD](04-module-1-ownership-and-setup-lld.md) (`tournament`, `tournament_rules`, `team`, `LockPolicy`, `ImpactCalculator`), [09 module 3 LLD](09-module-3-auction-and-squads-lld.md) (`squad_member` — a team's available roster after the auction and any replacements).
Covers rules: BR-FIX-01 to 07 · BR-MAT-01, 02, 03, 05, 05a, 06 · BR-WDR-04 (lock flag only), 05, 06, 07 · BR-INT-05, 06 (recording only) · C-21 to C-24, C-29, C-31, C-60, C-69.
Acceptance criteria: AC-FIX-01 to 07 · AC-MAT-01, 02 (structural half only), 03, 03a · AC-WDR-04, 05, 06 (lock flag only), 07 · AC-INT-05, 06, 07.

> **Verification note.** Read: the decision log (C-21 to C-24, C-29, C-31, C-60, C-63, C-69), business rules §"Fixtures"/"Match"/"Withdrawal"/"Interruption", the matching acceptance criteria, `03-workflows.md` §5/6/8/11, `04-edge-cases.md` E-17/18/19, V002 (`tournament`, `tournament_rules`, `team`), V007 (`squad_member`), `LockPolicy.java`, `ImpactCalculator.java`, `ScorerHomePage.tsx` (confirms fixtures don't exist yet and scoring opens "once fixtures exist (module 5)"). Not read: `SetupService`/`RulesRepository` save path in full (needed to confirm exactly where to hook fixture regeneration — flagged below), `ViewerService` allow-list helper signatures (assumed consistent with modules 1–3). Not written: standings, NRR, or any points/ranking code — see §A "Deferred", item P-49.

---

## A. Scope: what ships now vs deferred

**Ships in module 4**

1. Fixture generation for all three formats (BR-FIX-01 to 07, C-21):
   - **League (round-robin):** circle method, single or double, per `tournament_rules.round_robin`.
   - **Knockout-only:** recorded random draw, byes to one team per round when the count remaining is odd, full bracket fixed at setup (C-23, C-24).
   - **League plus playoffs:** league fixtures generated as above, **plus placeholder playoff fixtures** in the shape the chosen format requires (Top-4, IPL-style or Top-2 — BR-FIX-03), with placeholder labels ("1st place v 4th place") instead of team IDs. Which real teams fill those placeholders is **deferred** — see P-49.
   - Regeneration when team count or format changes during setup, before the auction (BR-FIX-07); locks at `auction_started_at` (already enforced by the existing `LockPolicy.AUCTION_FIELDS`, which already contains `teamCount`, `roundRobin`, `playoffFormat`).
2. Fixture editing: date, time, court only (BR-FIX-01, AC-FIX-02). No add, delete or re-pair control, at any time.
3. Knockout bracket advancement: when a knockout-stage match's winner is known, the winner is written into the next round's slot (BR-FIX-06). The write path that *decides* a winner (toss, scoring, Official approval) is module 5; module 4 ships the advancement method and its own tests call it directly rather than through a live match (see P-50).
4. Lineup selection (BR-MAT-01): the organizer picks the playing side from the team's active `squad_member` roster for a given fixture. Headcount rules (BR-WDR-05/07): full playing side when enough players are available; playing side − 1 accepted only when short; anything short of that is rejected with a walkover direction.
5. Bowling-pattern feasibility check at lineup submission (BR-MAT-05, new BR-MAT-05a / C-69): enough distinct players to cover the configured pattern, with the one-short / one-repeat-bowler exception flagged for module 5's live confirmation gate (see P-50).
6. Walkover, recorded only before the toss (BR-INT-05, 06): the organizer records which team is present, or that both are absent, with a reason. For a knockout match this also advances the present team (reuses item 3). **Recording stops at the fact** — the point/NRR/statistics effects of a walkover are computed by the standings engine, which doesn't exist yet (same boundary as item 1's playoff placeholders, P-49).
7. Viewer-facing fixture list / bracket (public, read-only): schedule, pairing or placeholder, court, status, and the lineup once it's set.
8. Screens: fixtures list + edit, lineup picker with live pattern feedback, walkover dialog, public fixtures/bracket page.

**Deferred**

| ID | Deferred item | Why | Goes to |
|----|---------------|-----|---------|
| **P-49** | Filling playoff placeholders from the final league table (BR-FIX-04, AC-FIX-03/04/05), and the point/NRR/statistics effect of a walkover or an Official result (BR-INT-03/05/06, BR-STD rules) | Both need the points/tie-breaker/NRR ranking engine (C-10, C-12, C-13), which no module has built yet. The development plan assigns "standings and NRR" to module 6, but `03-workflows.md` §8/§11 shows the actual trigger is "organizer approves an Official result" — module 5. **This sequencing question (does the ranking engine ship as part of module 5's Official-result pipeline, or is it built standalone before module 6's viewer screens) needs an owner decision when module 5's design starts, not now** — flagging it here only so it isn't missed, the same way module 3 flagged P-42. | Module 5 or 6 (owner to confirm timing when that design starts) |
| **P-50** | The live, per-over mechanics of BR-MAT-04 (no consecutive overs) and the C-69 repeat-bowler flow ("the short-handed team names who bowls the extra over, the batting side confirms **before that over**") | These happen ball-by-ball during a live match, which is module 5's scorer screen. Module 4 only checks at lineup submission that a valid bowling sequence *could* exist (BR-MAT-05/05a); it stores a `repeat_bowler_needed` flag module 5 reads before that fixture's last over, rather than guessing which over needs it in advance. | Module 5 |
| **P-51** | "Replacement eligible from the next fixture whose lineup isn't locked" (BR-WDR-04, second half) | `SquadService.replace` (module 3) only needs a yes/no "is this fixture's lineup locked" answer. Module 4 exposes `match.lineup_locked_at`, but wiring it into module 3's replacement-candidate screen is a one-line follow-up once both exist — doing it now would touch module-3 code outside this module's scope. | Immediately after module 4 ships, as a small follow-up to module 3 |

These are sequencing choices, not rule changes — same style as modules 2 and 3's deferrals.

---

## B. Low-level design

### B.1 Design decisions (technical, for the owner's review, not blocking)

| # | Decision | Why |
|---|----------|-----|
| **P-52** | **One `match` row per fixture, covering all three stages (league, knockout, playoff).** A `stage` column plus nullable `round_robin_round` / `knockout_round` / `slot_label` distinguish them, instead of three separate tables. | Fixture editing (date/time/court), the public list, and bracket advancement are identical operations across stages; one table avoids three near-duplicate services. Module 3 used the analogous single-table choice for `auction_lot` across both rounds. |
| **P-53** | **Placeholder slots are real rows with `home_team_id`/`away_team_id` left `NULL` and `home_placeholder`/`away_placeholder` text filled in**, not a separate "bracket shape" structure. | The viewer list and the organizer's fixture list read one query either way; "Winner SF1" is just `away_placeholder` until module 5/6 (P-49) writes the real `team_id`. |
| **P-54** | **The bowling-pattern check is a pure function of lineup size and `tournament_rules` pattern fields — no SQL.** `BowlingPatternChecker.check(lineupSize, oversPerSide, patternType, customPattern)` → `FEASIBLE` / `FEASIBLE_NEEDS_REPEAT_BOWLER` / `REJECTED(reason)`. | Same pure-Java, no-Spring style as `RulesValidator`, `PoolFeasibilityChecker`, `AllocationSolver`. Preview (while picking players) and save use the same call (AGENTS rule 4). |
| **P-55** | **Fixture (re)generation is idempotent and replaces, not appends.** `FixtureService.regenerate(tournamentId)` deletes every `match` row for that tournament with `status = 'SCHEDULED'` (untouched fixtures only — see guard below) and reinserts the full set. | Matches BR-FIX-07's "regenerated if the team count or format changes during setup, with the impact shown." A fixture that already has a lineup set, a walkover, or any later-module status is left alone and blocks a silent regenerate (see guard in B.4). |

### B.2 Data model: `V008__fixtures_and_lineups.sql`

Same isolation pattern as V002–V007: `tournament_id` on every row, composite `UNIQUE (id, tournament_id)` where referenced, composite FKs to `team (id, tournament_id)`, cascade on tournament delete.

**`match`**

| Column | Type | Notes |
|---|---|---|
| id | uuid PK | |
| tournament_id | uuid | |
| stage | text | `LEAGUE` / `KNOCKOUT` / `PLAYOFF` |
| round_robin_round | int null | League only, 1-based |
| knockout_round | int null | Knockout or playoff only, 1-based |
| slot_label | text null | e.g. `SF1`, `Q1`, `Eliminator`, `Final` (playoff/knockout only) |
| home_team_id, away_team_id | uuid null | Composite FK → `team (id, tournament_id)`. Both null only for an unfilled bye-adjacent slot, which shouldn't occur per BR-FIX-05's "no second bye" rule — a defensive check, not an expected state. |
| home_placeholder, away_placeholder | text null | e.g. `"1st place"`, `"Winner SF1"` — set when the corresponding `*_team_id` is null (P-53) |
| bye | boolean, default false | True for a knockout round's bye slot; `away_team_id` and `away_placeholder` stay null |
| scheduled_date, scheduled_time | date, time null | Organizer-set (BR-FIX-01) |
| court | text null | |
| status | text | `SCHEDULED` / `LINEUPS_SET` / `WALKOVER` / `ABANDONED_BOTH_ABSENT`. **Module 5 will add `LIVE`, `SUSPENDED`, `AWAITING_CONFIRMATION`, `RETURNED`, `OFFICIAL`, `UNDER_CORRECTION`, `SUPER_OVER` via a later migration that drops and re-adds this CHECK — the same pattern V007 used for `refund.reason_code`.** |
| winner_team_id | uuid null | Set by walkover (this module) or later by module 5's Official-result approval |
| walkover_reason | text null | |
| lineup_locked_at | timestamptz null | Set when the lineup is submitted (P-51) |
| created_at, updated_at | timestamptz | |
| version | int | Optimistic locking, same pattern as `team`/`auction` |

Constraints: `UNIQUE (id, tournament_id)`. A partial unique index `(tournament_id, round_robin_round, home_team_id, away_team_id) WHERE stage = 'LEAGUE'` guards against a regeneration bug producing a duplicate pairing (AC-FIX-01's "no missing or duplicate pairing" is primarily a generator-correctness property, checked by tests, but the index is a cheap backstop).

**`match_lineup`**

| Column | Type | Notes |
|---|---|---|
| id | uuid PK | |
| tournament_id | uuid | |
| match_id | uuid | Composite FK → `match (id, tournament_id)` |
| team_id | uuid | Composite FK → `team (id, tournament_id)` |
| squad_member_id | uuid | Composite FK → `squad_member (id, tournament_id)` |
| submitted_at | timestamptz | |

`UNIQUE (match_id, squad_member_id)` (no player twice in one team's lineup — trivially true since `squad_member_id` already implies one team, but kept as a direct guard). `UNIQUE (match_id, team_id, squad_member_id)` is redundant with the above and omitted. A separate partial unique index isn't needed for headcount; headcount is checked in the service (B.3), since "playing side vs playing side − 1" depends on how many are *available*, not a fixed count the database can enforce alone.

**`repeat_bowler_needed`** isn't a separate table — it's a boolean column on `match_lineup`'s parent, added directly to `match`: `repeat_bowler_needed boolean not null default false` (per team would need two columns or a side-indicator; since only one team can be short per BR-WDR-07, a single `repeat_bowler_team_id uuid null` column is simpler and is what ships).

**No alterations to existing tables.** `tournament_rules`, `team`, `squad_member` are read-only from this module's point of view.

### B.3 Rules engine: package `com.bolibazz.fixtures.rules`

Pure Java, no Spring, no SQL — same convention as `RulesValidator` and `AllocationSolver`.

**`RoundRobinGenerator`**

- `List<Pairing> singleRoundRobin(List<UUID> teamIds)`: standard circle method. With an odd team count, add one "bye" placeholder team for the rotation and drop any pairing against it — `RoundRobinGenerator` works in terms of generic team IDs and the caller never passes an odd *league* count in practice, since BR-FIX-02 doesn't define league byes (only knockout does); if a league ever needs one (it currently doesn't per the brief), this still degrades sensibly.
- `doubleRoundRobin(List<UUID> teamIds)`: the single round-robin's fixtures, plus the same pairings with home/away swapped as a second leg — "home/away" has no venue meaning here (box cricket, same venue), it only fixes which rounds the return pairing falls in.
- Self-check: a table-driven test asserts, for 6 teams single (15 matches / 5 rounds, each team once per round) and double (30 matches), that every pairing is unique and no team appears twice in one round — directly AC-FIX-01.

**`KnockoutBracketGenerator`**

- `Bracket draw(List<UUID> teamIds, RandomGenerator rng)`: recorded random draw (C-23, C-24). Each round: if the count remaining is odd, draw one bye team (never the same team twice across rounds while another arrangement avoids it — C-24's "no second bye" rule); otherwise pair everyone. Returns every round's slots, byes included, with `slot_label`s assigned per round (`R1M1`, `R1M2`, …, `Final`) — exact label scheme is free; the acceptance criteria only check structure and viewer visibility, not label text.
- Self-check: the worked examples in C-23/AC-FIX-07 (6 teams → 3/1+bye/final, 5 teams → 2+bye/1+bye/final, 8 teams → no byes) as table-driven tests, plus a property test that total matches = teams − 1 for team counts 2–32.

**`PlayoffShapeGenerator`**

- `List<PlaceholderSlot> shape(PlayoffFormat format, int teamCount)`: returns the fixed placeholder structure (BR-FIX-03) — e.g. Top-4: `SF1("1st place","4th place")`, `SF2("2nd place","3rd place")`, `Final("Winner SF1","Winner SF2")`. No randomness; the shape is deterministic per format.
- Validates the format's minimum team count (Top-4/IPL ≥ 4, Top-2 ≥ 3) and returns a named violation otherwise (AC-FIX-06).

**`BowlingPatternChecker`** (BR-MAT-05, 05a / C-69 — P-54)

```
required = patternType == FRESH_EVERY_OVER ? oversPerSide : customPattern.length
if lineupSize >= required:  FEASIBLE
if lineupSize == required - 1:  FEASIBLE_NEEDS_REPEAT_BOWLER
else:  REJECTED("<lineupSize> players can't bowl <oversPerSide> fresh-bowler overs.")
```

Self-check: table-driven — 8 players/8 fresh overs → FEASIBLE; 7/8 → FEASIBLE_NEEDS_REPEAT_BOWLER (AC-MAT-03a); 6/8 → REJECTED (AC-MAT-03); 4 players / pattern {2,1,1} (4 overs, 3 distinct bowlers needed) → FEASIBLE; 2 players / same pattern → REJECTED, since that's two short, not one (BR-WDR-07 territory, not BR-MAT-05a).

**`LineupHeadcountChecker`** (BR-WDR-05, 07 / AC-MAT-01, AC-WDR-04, 05, 07)

```
available = team's active squad_member count
required  = tournament_rules.playing_side
if available >= required:   lineup must be exactly `required` (no smaller lineup accepted — AC-MAT-01's "only when fewer available")
if available == required-1: lineup must be exactly `available` (plays one short)
if available <  required-1: REJECTED — "Kings have <available> available; a walkover is required." (BR-WDR-07)
```

### B.4 Service layer: package `com.bolibazz.fixtures`

**`FixtureService`**

- `regenerate(tournamentId)`:
  1. `TournamentService.ownedForUpdate(user, tid)` (404, never 403).
  2. Guard: if any existing `match` row has `status NOT IN ('SCHEDULED')` or has a `match_lineup` row, fail with 409 `FIXTURES_IN_PROGRESS` instead of silently deleting recorded work — regeneration is only safe before anything has started (consistent with the overall lock at `auction_started_at`, but this guard also covers the narrower window where, say, a walkover was recorded on a league match before the organizer tweaks team count again during setup).
  3. Delete all `SCHEDULED` rows for the tournament; regenerate league fixtures via `RoundRobinGenerator` or `KnockoutBracketGenerator`; for `LEAGUE_PLAYOFFS`, also insert `PlayoffShapeGenerator`'s placeholder rows.
  4. Return the full list plus an impact summary (added/removed count), mirroring `ImpactCalculator`'s preview style (BR-FIX-07's "impact shown").
  5. **Hook point, not yet wired:** this should be called automatically whenever `tournament_rules.team_count`, `format`, `round_robin` or `playoff_format` changes via the existing settings-save path (`RulesRepository`/`SetupService` — file not read in this pass, flagged in the verification note). Until that one-line hook lands, module 4 ships a manual "Regenerate fixtures" button on the new Fixtures screen as the safe interim (it's idempotent and shows the impact either way, so nothing is lost by making it manual first).
- `updateSchedule(matchId, date, time, court)`: no other field is writable (BR-FIX-01, AC-FIX-02); 404 for a match ID from another tournament.
- `recordWalkover(matchId, presentTeamIdOrNull, reason)`:
  - Blocked once `scheduled_date`'s toss would already be recorded — in practice this module has no toss concept yet, so the guard is simply `status = 'SCHEDULED'` or `'LINEUPS_SET'` (AC-INT-07's "toss recorded → walkover unavailable" becomes enforceable once module 5 adds the `LIVE` status; until then, a match can't reach a later status by any path this module provides, so the guard is correct by construction, not yet exercised by a same-module test).
  - `presentTeamIdOrNull = null` → `status = 'ABANDONED_BOTH_ABSENT'`, no winner.
  - Otherwise → `status = 'WALKOVER'`, `winner_team_id = presentTeamId`. If `stage IN ('KNOCKOUT','PLAYOFF')`, call `advanceWinner` (below).
  - Writes an audit-log entry (organizer action, same `Audit.record(...)` convention as modules 1–3).
- `advanceWinner(matchId, winnerTeamId)`: finds the next-round `match` row whose `home_placeholder`/`away_placeholder` references this match's `slot_label` (e.g. `"Winner R1M2"`) and writes `winnerTeamId` into the corresponding `*_team_id`, clearing the placeholder text. Idempotent (re-running with the same winner is a no-op; a different winner is a defensive 500 — the earlier result must have been corrected first, which is module 5/6 territory).

**`LineupService`**

- `eligiblePlayers(matchId, teamId)` → every `ACTIVE` `squad_member` for that team (module 3's roster), for the picker screen.
- `submit(matchId, teamId, squadMemberIds)`:
  1. `LineupHeadcountChecker` against `squadMemberIds.size()` and the team's available count.
  2. `BowlingPatternChecker` against the resulting lineup size and `tournament_rules`' pattern fields. `FEASIBLE_NEEDS_REPEAT_BOWLER` doesn't block — it sets `match.repeat_bowler_team_id = teamId` for module 5 to read (P-50).
  3. Replace that team's `match_lineup` rows (delete + insert, same team only — the other team's lineup is independent and may already be set).
  4. When **both** teams have a lineup, set `match.status = 'LINEUPS_SET'` and `match.lineup_locked_at = now()` (P-51's flag).
  - 422 codes: `LINEUP_WRONG_SIZE` (with the exact accepted size in the message), `BOWLING_PATTERN_INFEASIBLE`, `WALKOVER_REQUIRED` (headcount two or more short).

**`FixtureViewService`**

- Organizer: full fixture list with real team names, placeholders, schedule, status, `repeat_bowler_team_id`.
- Public (viewer code): same shape, through an explicit allow-list record (AGENTS rule 3) — no `squad_member_id`s beyond name/role (already public once sold, per module 3), no organizer-only fields (there are none private here beyond the walkover reason, which is fine to show — BR-INT-05 doesn't restrict it).

### B.5 REST endpoints

Organizer base path: `/api/v1/tournaments/{tid}/fixtures`. Writes need CSRF; `updateSchedule`, `recordWalkover` and `submit` need `If-Match: <match.version>`.

| Method and path | Body → result | Errors |
|---|---|---|
| `GET /` | → `[MatchView {id, stage, round, slotLabel, homeTeam\|homePlaceholder, awayTeam\|awayPlaceholder, bye, date, time, court, status, winnerTeam, repeatBowlerTeam, version}]` | — |
| `POST /regenerate` | → `{matches: [MatchView], added, removed}` | 409 `FIXTURES_IN_PROGRESS` |
| `PATCH /{matchId}` | `{date?, time?, court?}` → `MatchView` | 404 (another tournament's match), 409 `STALE_MATCH` |
| `POST /{matchId}/walkover` | `{presentTeamId?: uuid, reason}` → `MatchView` | 422 `WALKOVER_NOT_ALLOWED` (lineup already set and locked beyond this module's own states) |
| `GET /{matchId}/lineups/{teamId}/eligible-players` | → `[{squadMemberId, name, role, photoUrl}]` | — |
| `POST /{matchId}/lineups/{teamId}` | `{squadMemberIds: [uuid]}` → `MatchView` plus `{accepted, requiredSize, repeatBowlerNeeded}` | 422 `LINEUP_WRONG_SIZE`, `BOWLING_PATTERN_INFEASIBLE`, `WALKOVER_REQUIRED`; 409 `STALE_MATCH` |

Viewer: `GET /api/v1/viewer/{code}/fixtures` → public `MatchView` list (same shape, no private fields to strip beyond what's already excluded above).

Watch for OpenAPI name collisions (per modules 2/3's experience): prefix new DTOs `Match…` / `Lineup…`.

### B.6 Screens (`web/src/features/fixtures/`)

| # | Screen | Key behaviour |
|---|--------|---------------|
| S24 | Fixtures list (organizer) | Round-robin table or knockout bracket tree (by format); edit date/time/court inline; "Regenerate fixtures" with an impact summary before confirming; Walkover action per unplayed fixture |
| S25 | Lineup picker (organizer) | Team's active squad as a checklist; live count vs required/accepted size; inline bowling-pattern feedback ("7 selected — one player will need to bowl a second over, with the batting side's confirmation on the day" for `FEASIBLE_NEEDS_REPEAT_BOWLER`); Submit disabled until feasible or a walkover is directed instead |
| S26 | Public fixtures / bracket (`/v/{code}/fixtures`) | Read-only version of S24's data, placeholders shown as "1st place v 4th place" / "Winner SF1" until filled |

### B.7 Tests (TestNG, P-38 convention; names contain the AC IDs)

| Level | What |
|---|---|
| Unit | `RoundRobinGeneratorTest` (AC_FIX_01, both single/double, several team counts), `KnockoutBracketGeneratorTest` (AC_FIX_07, the 5/6/8-team worked examples, teams − 1 property test), `PlayoffShapeGeneratorTest` (AC_FIX_03/04/06), `BowlingPatternCheckerTest` (AC_MAT_03/03a, custom-pattern cases), `LineupHeadcountCheckerTest` (AC_MAT_01, AC_WDR_04/05/07) |
| Integration | `FixtureRegenerateIT` (AC_FIX_02 field restriction, regenerate blocked once a lineup exists), `LineupSubmitIT` (both-teams-set → `LINEUPS_SET`, repeat-bowler flag set/cleared), `WalkoverIT` (AC_INT_05/06/07, knockout advancement via `advanceWinner`), isolation (another organizer's match/team IDs → 404) |
| Privacy | `PublicFixturesPrivacyIT` (placeholders and walkover reasons are fine to expose; confirms nothing else leaks) |
| API / Bruno / E2E | Bruno fixtures leg; Playwright: regenerate → edit schedule → submit both lineups (one short-handed, showing the repeat-bowler banner) → record a walkover on an unrelated match → public fixtures page reflects all of it |

---

Not verified: the exact hook point in `SetupService`/`RulesRepository` for automatic regeneration on a team-count/format change (shipped as a manual button in the meantime, see B.4); whether `ViewerService`'s allow-list helper can be reused as-is or needs a small addition for this module's shapes.

Biggest open question: **P-49** — which module actually builds the points/tie-breaker/NRR ranking engine that playoff-placeholder filling and walkover scoring effects depend on. This doesn't block module 4 (it ships placeholders and the fact-recording half only), but it should be settled before module 5's design starts, the same way O-12 was settled before this one.
