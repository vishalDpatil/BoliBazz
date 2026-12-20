# BoliBazz – Module 3 Low-Level Design: Auction and Squads

Version: 0.2 — open business-rule questions resolved by the owner 2026-12-14 (see §C); building from this design now, same working pattern as Module 2 (build, test, demo, then formal acceptance)
Date: 2026-12-14
Builds on: [07 module 2 LLD](07-module-2-registration-and-payments-lld.md) (`applicant`, `refund`, `PoolFeasibilityChecker`, P-36 domain-state idempotency), [04 module 1 LLD](04-module-1-ownership-and-setup-lld.md) (`tournament.auction_started_at`, `LockPolicy`, `price_group`, `team`, `idempotency_key`, `audit_log`, `ViewerService`).
Covers rules: BR-APP-05 · BR-AUC-01 to 10 · BR-RND-01 to 08 · BR-TOP-01 to 06 · BR-WDR-02 to 04 · BR-DSP-01 to 04 · C-04, C-05, C-28, C-35, C-38, C-41, C-43, C-45, C-55.
Acceptance criteria: AC-AUC-01 to 10 · AC-RND-01 to 08 · AC-TOP-01 to 05 · AC-WDR-02, 03, 06 (stats-kept half only), 08 · AC-DSP-01 to 04.

> **Verification note.** The adviser who drafted this read the decision log, business rules §4/5/7/8/9/17/18, the AUC/RND/TOP/WDR/DSP acceptance criteria, LLD 07, the module-2 implementation notes, V002/V003/V004/V006, `TournamentService`, `ViewerService`, `PoolFeasibilityChecker`, `ApplicantRepository`, `IdempotencyRepository`. Not read: `LockPolicy` field list, `RulesValidator` (whether a group price may be below the default base price), `LifecycleService` delete path, the NFR doc's live-update target, `05-development-plan.md` module-3 row, `ApplicantService`. Items depending on those are marked **unverified — needs a second pass**.

---

## A. Scope: what ships now vs deferred

**Ships in module 3**

1. Auction start with the full BR-APP-05 recheck; settings lock (C-38) via the existing `auction_started_at` milestone.
2. Round 1: random set draw, random player draw within the set (BR-RND-01). Manual bids (BR-AUC-01) with base or group opening price, minimum increment, team fit, and the **whole-auction feasibility check** with named reasons (BR-AUC-02 to 06). Undo of the latest bid (BR-AUC-10). Close/sell once, with concurrency guards (BR-AUC-07/08).
3. Round 2: only sets that still have unsold players reopen, one opportunity per player, single-team automatic assignment, final random valid-allocation draw, base-price charging, protection for later sets, finish check (BR-RND-02 to 08).
4. Top-ups: locked terms, idempotent equal credit to every team, activation cap across both rounds, between players only, blocked bids revalidated on re-entry (BR-TOP-01 to 06).
5. Append-only auction history, organizer view plus a public subset (BR-AUC-09, C-45).
6. Squads view for the organizer and for viewers (how each player was acquired, price, purse spent and left).
7. Post-auction withdrawal of a sold player and replacement from pending paid applicants at the default base price, with purse history entries (BR-WDR-02 to 04). If no replacement is found, the withdrawal still stands and the squad is short (C-28). Lineups are module 4.
8. Big-screen and viewer live auction view, **polling-based** (see P-41).

**Deferred (new proposed decisions, same style as P-37)**

| ID | Deferred item | Why | Goes to |
|----|---------------|-----|---------|
| **P-39** | Squad exports and share cards: PDF, Excel, sold-player card, team card (C-46, BR-EXP-01 to 06; P-16 also still open) | A large reporting feature (PDF/Excel/image rendering, new dependencies) that nothing else in the auction needs. The squads read model built here is exactly what the exports will read. | Module 3b, or module 6 alongside the viewer portal |
| **P-40** | The 800-player (32 × 25) load test of the feasibility check (C-63) | No load-test infrastructure exists, and C-63 assigns it to staging. **Kept here:** a single-thread unit timing test of `AllocationSolver` at 32 × 25 with a time budget. It needs no infrastructure and catches a pathological solver early. | Module 7 (staging) |
| **P-41** | Server-Sent Events push with sequence replay (C-55) | C-55 already approves 3–5 s polling as the fallback, so polling is a compliant first build. SSE adds connection management, proxy (Caddy) buffering configuration and reconnect/replay tests. Those are worth building only once load can be measured, and that happens in module 7. `auction_event.seq` is designed now so SSE can replay from it later without a schema change. Code comment: `shortcut: polling every 2 s, upgrade to SSE (C-55) once module-7 load tests show polling cost or latency is a problem`. | Before or alongside module 7 |
| **P-42** | A replacement's eligibility "from the next fixture whose lineup isn't locked" (BR-WDR-04, second half) and short-handed play (BR-WDR-05 to 07) | Fixtures and lineups don't exist yet. Module 3 only records the withdrawal and the replacement, with timestamps. | Module 4 |

These are **sequencing choices, not rule changes**.

---

## B. Low-level design

### B.1 Design decisions (technical, for the owner's review, not blocking)

| # | Decision | Why |
|---|----------|-----|
| **P-43** | **One optimistic version per auction.** Every auction write sends `If-Match: <auction.version>`. Every accepted change (bid, undo, close, draw, top-up, automatic sale) increments it. A stale write returns `409 STALE_AUCTION` with the full current auction state in the body. | This one rule covers BR-AUC-07 (double or concurrent close), BR-AUC-08 (stale bid) and AC-AUC-07 with a single mechanism. The auction is a single sequential process, so per-lot versions add nothing. |
| **P-44** | **Idempotency for auction writes is a column on the domain row, not the `idempotency_key` table.** `auction_event.idempotency_key` is unique per tournament. A retry with the same key returns `200` with the current state and does nothing. The key is checked **before** `If-Match`, so a retried request whose first attempt succeeded doesn't come back as a false 409. | C-55 requires a key on every bid, sale and top-up. The existing `IdempotencyRepository` only stores a `tournamentId` response, so using it here would mean widening it. The event row already exists, so the de-duplication check costs nothing. |
| **P-45** | **A blocked bid is committed as a `BID_BLOCKED` event, then returned as 422.** The service returns a result object; it doesn't throw. | BR-AUC-09 requires blocks in the history. Throwing `ApiException` inside `@Transactional` would roll the event row back. **Builders: this is the one place where the throw-for-422 pattern must not be used.** |
| **P-46** | **Blocked bids are organizer-only in the history.** Viewers see bids, undos, sold, unsold, automatic sales, draws and top-ups. | C-45's banner list has no "blocked" entry. A block message names purses and teams' constraints, which is useful to the organizer and noise on a TV. |
| **P-47** | **"Sold" lives in `squad_member`, not in `applicant.status`.** Applicant statuses are unchanged. A post-auction withdrawal sets `applicant.status = WITHDRAWN` (the existing close path) **and** `squad_member.status = WITHDRAWN`. | Keeps module 2's lifecycle and the BR-APP-07 pool count working unchanged. |
| **P-48** | **Purse is a ledger (`purse_entry`). Points left = SUM(points).** Nothing stores a running balance. | Gives the purse history BR-WDR-03 and the exports need (start, top-ups, spent, refunded, charged) for free, and can never drift. |

### B.2 Data model: `V007__auction.sql`

All tables follow the V004/V006 isolation pattern: `tournament_id` on every row, a composite `UNIQUE (id, tournament_id)` where another table references the row, and composite FKs to `team (id, tournament_id)` and `applicant (id, tournament_id)`. All cascade on tournament delete.

**`auction`**: one row per tournament, created at start.

| Column | Type | Notes |
|---|---|---|
| tournament_id | uuid PK → tournament | |
| status | `RUNNING` / `FINISHED` | |
| round | int, 1 or 2 | |
| set_order | text[] | Role sets drawn so far in the current round, in order (BR-RND-01) |
| current_role | text null | Active set |
| current_lot_id | uuid null | The open lot, if any |
| topups_used | int, default 0 | Denormalised count, checked against `tournament_rules.topup_max` |
| started_at, finished_at | timestamptz | |
| version | int | P-43 |

**`auction_lot`**: one bidding opportunity for one player in one round.

| Column | Type | Notes |
|---|---|---|
| id | uuid PK | |
| tournament_id | uuid | |
| applicant_id | uuid | Composite FK → applicant |
| round | int, 1 or 2 | |
| role | text | Copied from `approved_role` (locked since the auction started) |
| opening_price | int | Group price or default, snapshotted at draw (BR-AUC-02) |
| price_group_name | text null | Snapshot, for display |
| draw_seq | int | Order within the round |
| status | `OPEN` / `SOLD` / `UNSOLD` / `PENDING` | `UNSOLD` = Round 1 with no bid, carried to Round 2. `PENDING` = Round 2 with no bid, waiting for automatic assignment (BR-RND-03). |
| closed_at | timestamptz null | |

Constraints: `UNIQUE (tournament_id, applicant_id, round)` enforces one opportunity per round (BR-RND-03). A partial unique index on `(tournament_id) WHERE status = 'OPEN'` allows at most one open lot.

**`auction_bid`**

| Column | Type | Notes |
|---|---|---|
| id | uuid PK | |
| tournament_id | uuid | |
| lot_id | uuid → auction_lot | |
| team_id | uuid → team | |
| amount | int > 0 | |
| seq | int | Order within the lot |
| status | `ACTIVE` / `UNDONE` | |
| created_by, created_at | | |
| undone_at, undone_by | | |

`UNIQUE (lot_id, seq)`. The current highest bid is the highest-`seq` `ACTIVE` bid.

**`squad_member`**

| Column | Type | Notes |
|---|---|---|
| id | uuid PK | |
| tournament_id | uuid | |
| team_id | uuid | |
| applicant_id | uuid | **`UNIQUE (applicant_id)`**: a player can be sold only once, enforced at the database level (BR-AUC-07, AC-AUC-08) |
| role | text | |
| price | int | |
| acquired_via | `BID` / `AUTOMATIC` / `REPLACEMENT` | |
| round | int null | |
| lot_id | uuid null | |
| status | `ACTIVE` / `WITHDRAWN` | |
| acquired_at | timestamptz | |
| withdrawn_at, withdrawn_reason | null | |
| replaces_member_id | uuid null, **UNIQUE** | A withdrawn member can be replaced only once (P-36 style) |

**`purse_entry`**

| Column | Type | Notes |
|---|---|---|
| id | uuid PK | |
| tournament_id | uuid | |
| team_id | uuid | |
| kind | `START` / `SALE` / `AUTOMATIC_SALE` / `TOPUP` / `REPLACEMENT_REFUND` / `REPLACEMENT_CHARGE` | |
| points | int | Signed |
| squad_member_id | uuid null | |
| topup_id | uuid null | |
| at | timestamptz | |

`UNIQUE (squad_member_id, kind)` and `UNIQUE (topup_id, team_id)` stop double charges and double credits (BR-TOP-02). Per C-68 a `TOPUP` purse entry is inserted only for the one team the activation was for.

**`topup_activation`**: the cash record, organizer-only (BR-TOP-04). **Per-team per C-68**, not shared.

| Column | Type | Notes |
|---|---|---|
| id | uuid PK | |
| tournament_id | uuid | |
| team_id | uuid → team | The one team credited and charged this activation (C-68) |
| seq | int ≥ 1 | `UNIQUE (tournament_id, seq)`, counted across the whole tournament regardless of team. Under concurrency the cap is enforced by `seq ≤ topup_max` and by the unique key (BR-TOP-03). |
| round | int | |
| points | int | Snapshot of the terms; credited only to `team_id` |
| fee_inr | int | Snapshot of the terms; paid by/attributed to `team_id` |
| activated_by, activated_at | | |

**`auction_event`**: append-only history (BR-AUC-09).

| Column | Type | Notes |
|---|---|---|
| id | uuid PK | |
| tournament_id | uuid | |
| seq | bigint | `UNIQUE (tournament_id, seq)`, allocated under the auction row lock. This is also the future SSE replay cursor (P-41). |
| type | text | `AUCTION_STARTED`, `SET_DRAWN`, `PLAYER_DRAWN`, `BID`, `BID_BLOCKED`, `BID_UNDONE`, `SOLD`, `UNSOLD`, `PENDING`, `AUTOMATIC_SALE`, `RANDOM_DRAW`, `TOPUP`, `ROUND_2_STARTED`, `AUCTION_FINISHED`, `PLAYER_WITHDRAWN`, `REPLACEMENT` |
| round | int null | |
| lot_id, applicant_id, team_id | null | |
| amount | int null | |
| reason_code, message | text null | Block reason, in plain English |
| public | boolean | False for `BID_BLOCKED` (P-46) |
| actor_type, actor_id | | `SYSTEM` for automatic sales and draws |
| idempotency_key | uuid null | `UNIQUE (tournament_id, idempotency_key)` (P-44) |
| at | timestamptz | |

Append-only trigger: block `UPDATE` always. Block `DELETE` only when `pg_trigger_depth() < 2`, so the C-64 admin tournament delete (FK cascade) still works. **Unverified — needs a test:** confirm the cascade path actually runs at depth ≥ 2, and check how `LifecycleService` deletes (if it deletes `audit_log` rows, the same issue already exists there).

**Alterations to existing tables**

- `refund.reason_code`: drop and re-add the CHECK to include `WITHDRAWAL_AFTER_AUCTION`. The default amount comes from the existing `tournament_rules.refund_after_auction_start` column, ₹0 by C-30.
- No change to `applicant` (P-47).

### B.3 Rules engine: package `com.bolibazz.auction.rules`

Pure Java, no Spring, no SQL, same as `RulesValidator`, `ImpactCalculator` and `PoolFeasibilityChecker`. It reuses `PoolFeasibilityChecker.Role`, `RoleCounts` and `Limits` as they are. Preview and save go through the same code (AGENTS rule 4).

**`AuctionState` (record)**: a snapshot the service builds from the database.

- `Limits limits`
- `List<TeamState> teams`, where `TeamState(UUID id, String name, int pointsLeft, RoleCounts counts)`. Places left = `squadSize − counts.total()`.
- `List<Remaining> remaining`, where `Remaining(UUID applicantId, String name, Role role, int price, String groupName)`. Every approved player not yet in `squad_member`, across all sets and both rounds, **including** the player on the block. `price` is the applicable base or group price (BR-AUC-05: "each remaining player at their own applicable price").
- `with(UUID applicantId, UUID teamId, int price)` returns the state after that assignment.

**`BidRules`**: per-bid local checks. Each returns `Optional<Violation>`.

- `minimum(amount, openingPrice, currentHighestOrNull, increment)`. With no bid yet: `amount ≥ openingPrice`. Otherwise: `amount ≥ highest + increment`. Message: "Next valid bid is 550." (AC-AUC-01, 02, 03)
- `teamFit(TeamState, Role, amount, Limits)` (AC-AUC-05, BR-AUC-04):
  - no places left → "Kings' squad is full (8 of 8)."
  - role at its maximum → "Kings already have 4 Bowlers (maximum 4)."
  - `amount > pointsLeft` → "Kings have only 600 points."

**`AllocationSolver`**: the BR-AUC-05 / BR-RND-04, 05, 07 / BR-APP-05 core.

- `Feasibility check(AuctionState s)` returns `ok`, or `blocked(Violation)` with a named reason.
- `Feasibility checkAssignment(AuctionState s, UUID applicantId, UUID teamId, int price)` = `check(s.with(...))`. Used for every bid (at the bid amount) and every automatic assignment (at base price).
- `List<UUID> teamsThatCanTake(AuctionState s, UUID applicantId)` returns every team T for which `checkAssignment(s, p, T, p.price)` is ok. Used by BR-RND-04: if exactly one team, assign automatically. BR-RND-07 is satisfied automatically because the check covers every later-set player.
- `Optional<Map<UUID, UUID>> randomAllocation(AuctionState s, RandomGenerator rng)` handles the BR-RND-05 final draw. It is the same search with the team order shuffled at each step, so any allocation it returns is valid by construction (AC-RND-05: run 1,000 seeded times in tests and assert every result is valid).

**Algorithm (exact, not a heuristic)**

The question is whether every remaining player can be assigned so that each team ends with exactly `squadSize` players, every role count lands within [min, max], and each team's cost (players at their applicable price) is no more than its points left.

1. **Fast necessary checks first.** These produce the named reasons, in this order:
   1. Total places = number of remaining players (a guard; should always hold).
   2. Per team: points left ≥ sum of the k cheapest remaining prices, where k = places left. Message: "Kings would have 700 left but need 2 more players at 500 minimum each (1,000)." (AC-AUC-04)
   3. Per team and role: the team's count plus the remaining players of that role can still reach the role minimum; and the role maximum still allows the team to fill its places.
   4. Per remaining player: at least one team could take that player on its own (role max, place, purse ≥ price, and that team's other requirements). Message: "Karan (Gold, 800) could then go to no team." (AC-AUC-09; AC-RND-08 Dev/Aman)
2. **Exact search.** Group the remaining players into classes by (role, price). With 3 roles and a few price groups there are usually 6 or fewer classes. Depth-first, team by team (sorted by points left, descending): enumerate the vectors of class counts that fill the team's places within its role limits and purse. Memoise on (team index, remaining class-count vector). The first complete fill is the witness.
3. **Reason when step 1 passes but the search fails.** Name the most expensive remaining player who can't be placed in any witness attempt, using the same "could then go to no team" wording. Fallback message: "No way remains to fill every squad within the purses and role limits."
4. **Work budget.** `shortcut: budget of 2,000,000 search nodes, then block with SOLVER_BUDGET "Can't confirm this bid is safe; try a lower amount or contact support". Tune with the module-7 load test (P-40).` Blocking is the safe direction, because BR-RND-08 relies on every accepted action keeping a valid completion possible.

Self-check: AC-RND-08 runs end to end as a table-driven solver test. It exercises every named-reason branch.

**`AuctionDraw`**: random choices, with an injected `RandomGenerator` so tests are deterministic.

- `nextSet(remainingRolesWithPlayers)`
- `nextPlayer(playersInSet)`

### B.4 Service layer: package `com.bolibazz.auction`

Every write follows this sequence:

1. `TournamentService.ownedForUpdate(user, tid)` (404, never 403), then `requireNotArchived`.
2. `SELECT … FROM auction … FOR UPDATE`, which serialises all writes for the tournament.
3. Check the idempotency key (P-44).
4. Compare `If-Match` with `auction.version` → `409 STALE_AUCTION` with the state.
5. Act.
6. Write `auction_event` rows (seq = max + 1).
7. Increment `auction.version`.
8. `Audit.record(...)` for organizer actions.

**`AuctionService`**

- `start`:
  - Requires `auction_started_at IS NULL`.
  - Requires approved count = required pool (`ApplicantRepository.approvedCounts`, `PoolFeasibilityChecker`).
  - `AllocationSolver.check(initial state)` (BR-APP-05). On failure → 422 `AUCTION_INFEASIBLE` with the reason.
  - Sets `tournament.auction_started_at` (C-38 lock via the existing `LockPolicy`; **unverified** that top-up terms are in `AUCTION_FIELDS`, so check).
  - Inserts `START` purse entries and the `auction` row, round 1.
- `next`: only when no lot is open.
  - If the current set is exhausted, draw the next set.
  - If the round is exhausted:
    - Round 1 → Round 2 (only roles with `UNSOLD` lots; open question Q3 on order), or finish if nothing is unsold.
    - Round 2 → run the final draw (`randomAllocation`, `AUTOMATIC_SALE` at base price for each player, then one `RANDOM_DRAW` event), then finish.
  - Otherwise draw a player and open a lot.
  - Round 2 draws only from `UNSOLD` lots of Round 1 that have no Round 2 lot yet.
- `bid(lotId, teamId, amount)`:
  - Run `BidRules.minimum`, then `teamFit`, then `AllocationSolver.checkAssignment` at the bid amount.
  - If ok, insert the bid and a `BID` event.
  - If blocked, write a `BID_BLOCKED` event and return 422 (P-45).
- `undoLastBid(lotId)`: only while the lot is `OPEN` and has an `ACTIVE` bid. Marks the highest-seq bid `UNDONE` and writes a `BID_UNDONE` event (AC-AUC-10).
- `close(lotId)`:
  - With an active bid: insert `squad_member` (BID) and a `SALE` purse entry (−amount), lot → `SOLD`.
  - Without a bid: lot → `UNSOLD` in Round 1, `PENDING` in Round 2.
  - Then, **in Round 2 only**, run `autoAssignLoop`: for each `PENDING` player, `teamsThatCanTake`; if exactly one team, insert `squad_member` (AUTOMATIC) and an `AUTOMATIC_SALE` purse entry at base price. Repeat until nothing changes (BR-RND-04, 06, 07). Q1 covers scope.
  - The unique `applicant_id` in `squad_member` is the last-line guard for AC-AUC-08.
- `finishIfComplete`: checks BR-RND-08 (every approved player assigned once, every squad full, every role within limits, no negative purse). This is an assertion; a failure is a bug and returns 500 with a log entry.

**`TopUpService.activate(teamId)`** (BR-TOP-01 to 06, per-team per C-68)

| Condition | Response |
|---|---|
| `topup_max = 0` | 404 (no control offered, AC-TOP-03) |
| A lot is open | 422 `TOPUP_DURING_BIDDING` "Close or pass the current player first." (AC-TOP-05) |
| `topups_used ≥ topup_max` (tournament-wide count, any team) | 422 `TOPUP_LIMIT_REACHED` |

On success: insert `topup_activation` (team_id, seq = used + 1), **one** `TOPUP` purse entry for that team only, a `TOPUP` event (public, names the team and the points credited, but **not** `fee_inr`), and `topups_used + 1`. BR-TOP-05 needs no code beyond this: a re-entered bid always revalidates against the purses as they are now.

**`SquadService`**

- Squads read model.
- `withdrawSold(memberId, reason, refundAmount?)`:
  - Only when `auction.status = FINISHED`; else 422 `WITHDRAW_BEFORE_AUCTION_END` (AC-WDR-02).
  - Sets `squad_member` → `WITHDRAWN` and `applicant` → `WITHDRAWN` through the existing `ApplicantRepository.withdraw`.
  - Adds a refund row `WITHDRAWAL_AFTER_AUCTION` (default from `refund_after_auction_start`; a different amount needs a reason, BR-FEE-02).
  - Writes a `PLAYER_WITHDRAWN` event.
  - Idempotent by state (P-36).
  - Past statistics are untouched (nothing is deleted).
- `replacementCandidates(memberId)`: `PAYMENT_VERIFIED` applicants, each with the roles that (a) their declared skills allow (`PoolFeasibilityChecker.eligibleRoles`) and (b) keep the team within **both** the min and max of each role after the withdrawal (AC-WDR-03: Bat and AR allowed, Bowl blocked).
- `replace(memberId, applicantId, role)`:
  - Approve through the same path module 2 uses, with the pool cap counting active approved only (AC-WDR-08).
  - Insert `squad_member` (REPLACEMENT, price = **default** `base_price` per BR-WDR-03, `replaces_member_id`).
  - Purse entries: `REPLACEMENT_REFUND` +sale price and `REPLACEMENT_CHARGE` −base price (AC-WDR-03: +1,200 and −500).
  - Write a `REPLACEMENT` event.

**`AuctionViewService`**

- Organizer state.
- Public state: `ViewerService`-style **explicit allow-list records** (AGENTS rule 3).

### B.5 REST endpoints

Organizer base path: `/api/v1/tournaments/{tid}/auction`.

All writes need CSRF and `If-Match: <auction.version>`. Bid, close, next, top-up and replace also need an `Idempotency-Key` (C-55, P-44).

| Method and path | Body → result | Errors |
|---|---|---|
| `GET /` | → `AuctionStateView {status, round, currentRole, setProgress {role, left, total}, lot {lotId, applicantId, name, photoUrl, role, priceGroup, openingPrice, highestBid {teamId, amount}, bids[], nextValidBid}, teams[] {teamId, name, pointsLeft, filled, squadSize, roleCounts, roleLimits}, topups {used, max, pointsPerTeam}, version}` | — |
| `POST /start` | → `AuctionStateView` | 422 `POOL_NOT_FULL`, `AUCTION_INFEASIBLE`, `AUCTION_ALREADY_STARTED` |
| `POST /next` | → `AuctionStateView` (next player, new set or round, or final draw and finish) | 422 `LOT_OPEN`, `AUCTION_FINISHED` |
| `POST /lots/{lotId}/bids` | `{teamId, amount}` → 201 `AuctionStateView` | 422 `BID_BELOW_MINIMUM`, `TEAM_FULL`, `ROLE_MAXIMUM`, `PURSE_EXCEEDED`, `ALLOCATION_INFEASIBLE`, `SOLVER_BUDGET` (each with `violations[]` and the plain-English `message`); 409 `STALE_AUCTION`; 404 for a lot or team from another tournament |
| `POST /lots/{lotId}/undo` | → `AuctionStateView` | 422 `NO_BID_TO_UNDO`, `LOT_CLOSED` |
| `POST /lots/{lotId}/close` | → `AuctionStateView` plus `automaticSales[]` | 409 `STALE_AUCTION` (a double close lands here) |
| `POST /topups` | `{teamId}` → `AuctionStateView` | 422 `TOPUP_DURING_BIDDING`, `TOPUP_LIMIT_REACHED`; 404 when max = 0 |
| `GET /history?afterSeq=&limit=` | → organizer events, including blocks | — |
| `GET /topups` | → cash records (organizer only) | — |

Squads base path: `/api/v1/tournaments/{tid}/squads`.

| Method and path | Body → result |
|---|---|
| `GET /` | → `[{team, pointsStart, topups, spent, refunded, pointsLeft, members[] {memberId, name, role, price, acquiredVia, status, round}}]` |
| `GET /teams/{teamId}/purse-history` | → purse entries |
| `POST /members/{memberId}/withdraw` | `{reason, refundAmount?}`; idempotent by state |
| `GET /members/{memberId}/replacement-candidates` | → `[{applicantId, name, declaredSkills, allowedRoles[], blockedRoles[] {role, reason}}]` |
| `POST /members/{memberId}/replace` | `{applicantId, role}`; 422 `ROLE_NOT_ALLOWED`, `ALREADY_REPLACED` |

Viewer endpoints (viewer code, rate-limited like the existing viewer paths):

| Method and path | Result |
|---|---|
| `GET /api/v1/viewer/{code}/auction?afterSeq=` | → `PublicAuctionView {round, setProgress, lot {name, photoUrl, role, set, priceGroup, openingPrice, highestBid {teamName, amount}}, lastBids[≤5], teams[] {name, logoUrl, pointsLeft, filled, squadSize, roleCounts, roleLimits}, events[] (public only, seq > afterSeq, for banners), latestSeq, status}`. No `fee_inr`, no applicant IDs, no contact details, no blocked bids. |
| `GET /api/v1/viewer/{code}/squads` | → public squads (name, role, price, acquiredVia, photoUrl). Withdrawn players are shown as withdrawn. |

Polling: the client calls every 2 s with `afterSeq`. **Unverified:** the NFR's exact live-update target; 2 s assumes it is 5 s or more.

Watch for OpenAPI name collisions (T-10): prefix every new DTO with `Auction…` / `Squad…`.

### B.6 Screens (`web/src/features/auction/`)

| # | Screen | Key behaviour |
|---|--------|---------------|
| S18 | Auction control (organizer, phone and laptop) | Player card; current bid and "Next valid 550"; a team button grid, greyed with the reason for teams that are full or at their role maximum; amount field pre-filled with the next valid bid; Bid / Undo last bid / Close (Sold or Pass) / Next player. Top-up button only between players and only when max > 0. A block reason shows inline in plain English. 409 → replace the state from the response body and toast "Updated by another session." |
| S19 | Auction history (organizer) | Filterable list: type, team, amount, actor, time (AC-RND-06) |
| S20 | Squads (organizer) | Per-team cards: members, how acquired, price, spent and left; purse history drawer; Withdraw / Find replacement actions after the auction finishes |
| S21 | Replacement dialog | Candidate list with allowed and blocked roles and reasons; confirm shows "+1,200 refunded, −500 charged" |
| S22 | Viewer auction (phone) | Read-only version of S18's data |
| S23 | Big screen (`/v/{code}/big-screen`) | Large layout per BR-DSP-02; banners from new public events (Sold, Unsold, Automatic sale, Bid undone, Top-up); between players shows the next set and a summary; after `FINISHED` cycles team squads every 10 s (BR-DSP-04). No controls (AC-DSP-03). |

### B.7 Tests (TestNG for new classes, P-38; names contain the AC IDs)

| Level | What |
|---|---|
| Unit | `BidRulesTest` (AC_AUC_01/02/03/05), `AllocationSolverTest` (AC_AUC_04/06/09, AC_RND_04/05 seeded ×1000 / 07, the full AC_RND_08 walk-through, and a 32×25 timing guard under P-40) |
| Integration | `AuctionFlowIT` (AC_RND_01/02/03, AC_AUC_07 two parallel bids, AC_AUC_08 double close, AC_AUC_10, AC_RND_06), `TopUpIT` (AC_TOP_01 to 05), `PostAuctionWithdrawalIT` (AC_WDR_02/03/08), isolation (another organizer's lot, team or member IDs → 404), cascade delete with `auction_event` present |
| Privacy | `PublicAuctionPrivacyIT` (AC_DSP_03: no fee, phone, blocked bid or applicant ID in viewer JSON) |
| API / Bruno / E2E | Bruno auction leg; Playwright: start → bid → undo → sell → pass → Round 2 → automatic sale → finish → withdraw → replace; big screen shows banners (AC_DSP_01/02/04) |

---

## C. Business-rule questions — resolved by the owner (2026-12-14)

1. **Q1 – Scope of automatic assignment (BR-RND-04).** **Resolved: (a).** Automatic assignment only applies to Round 2 players whose single bidding opportunity has already passed with no bid. Every player keeps the one chance BR-RND-03 promises.
2. **Q2 – Top-up credit and fee (BR-TOP-02/04).** **Resolved, and it changed a confirmed rule.** A top-up is per-team: the organizer activates it for one named team; only that team's purse is credited, and that team is charged the real-money fee as a penalty for growing its own purse. Other teams get nothing from that activation. This supersedes the original C-05/BR-TOP-02 wording ("equal credit to every team") — recorded as **C-68** in `decision-log.md` (superseded wording at **S-06**), with `02-business-rules.md` BR-TOP-02/03/04 and `05-acceptance-criteria.md` AC-TOP-01 updated to match. The schema and service design above (`topup_activation.team_id`, `TopUpService.activate(teamId)`) already reflect this.
3. **Q3 – Round 2 set order.** **Resolved: random again**, reusing the same draw code as Round 1 (BR-RND-01).
4. **Q4 – "Random valid allocation" (BR-RND-05).** **Resolved: a randomised search is fine.** Any valid allocation the search returns is acceptable; it does not need to be uniformly random among all valid allocations.

---

Not verified: `LockPolicy` (whether top-up terms are already in the auction lock), `RulesValidator` (if a group price can be below the default base price, a replacement could push a purse negative), the `LifecycleService` cascade-delete path against the new append-only trigger, the NFR live-update target, and the module-3 row of the development plan.
Biggest risk: `AllocationSolver`'s worst-case cost with many distinct price groups at 32 × 25. It is exact but exponential in the worst case. It is bounded by a node budget that blocks rather than guesses, and the real numbers come from the module-7 load test (P-40).
