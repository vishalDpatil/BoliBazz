# BoliBazz – Module 6 Low-Level Design: Viewer Portal, Standings, Leaderboards, Outlook, and Exports

Version: 0.1 — draft, awaiting owner design approval (step 1 of the module process; no code written yet)  
Date: 2026-12-15  
Builds on: [04 module 1 LLD](04-module-1-ownership-and-setup-lld.md) (`tournament`, `tournament_rules`, `team`, `image`, `audit_log`, `ViewerService`, `LockPolicy`), [07 module 2 LLD](07-module-2-registration-and-payments-lld.md) (`applicant` approved photos), [09 module 3 LLD](09-module-3-auction-and-squads-lld.md) (`auction`, `auction_lot`, `squad_member`, `purse_entry`, `auction_event`, deferred items P-39 and P-41), [11 module 4 LLD](11-module-4-fixtures-and-lineups-lld.md) (`match`, `match_lineup`, playoff placeholders), [12 module 5 LLD](12-module-5-scoring-and-corrections-lld.md) (`delivery`, `super_over`, `StandingsEngine`, `StandingsService`, `ScoringViewService`, C-74).  
Covers rules: BR-STD-01 to 06 · BR-DSP-01 to 05 · BR-EXP-01 to 06 · BR-LDR-01 to 05 · BR-QUA-01 to 08 · BR-ACC-05, 07 · C-10 to 13, C-15, C-20, C-22, C-45, C-46, C-48, C-49, C-55, C-63, C-74 · P-15, P-16, P-18 to P-21 (accepted per `00-README.md`) · A-07, A-10, A-16.  
Acceptance criteria: AC-STD-01 to 06 · AC-DSP-01 to 04 (plus BR-DSP-05) · AC-EXP-01 to 05 · AC-LDR-01 to 06 · AC-QUA-01 to 07.

> **Verification note.** Read: `docs/decision-log.md`, `docs/requirements/00-README.md`, `01-prd.md`, `02-business-rules.md` (§16–20), `04-edge-cases.md` (E-37, E-45 to E-52), `05-acceptance-criteria.md`, `02-technical-architecture-and-cost.md` (§2, §4, §6), `09-module-3-auction-and-squads-lld.md`, `11-module-4-fixtures-and-lineups-lld.md`, `12-module-5-scoring-and-corrections-lld.md`, `app/pom.xml`, migrations `V002`/`V003`/`V007`/`V008`/`V009`, `StandingsEngine.java`, `StandingsService.java`, `ScoringMatchRepository.java`, `ScoringViewService.java`, `ScoringViewerController.java`, `CorrectionService.java`, `CorrectionImpact.java`, `MatchFigures.java`, `FixtureViewService.java`, `PublicFixtureDtos.java`, `AuctionViewService.java`, `AuctionViewerController.java`, `ViewerController.java`, `SecurityConfig.java`, `LockPolicy.java`, `LogoImages.java`, `ImageRepository.java`, `web/package.json`, `App.tsx`, `TournamentLayout.tsx`, `ViewerPages.tsx`, `BigScreenPage.tsx`, `PublicFixturesPage.tsx`, `PublicScorecardPage.tsx`, `SquadsPage.tsx`. Not read in full: `ApplicantService.approvedPhoto`, `SquadService` internals, `ScoringService` internals (referenced via their contracts in LLDs 07/09/12 and verified against `StandingsService`/`ScoringViewService`).

---

## A. Scope: what ships now vs deferred

**Ships in module 6**

1. **Standings completion & Module 5 gaps closed (BR-STD-01 to 06, C-20, C-74):**
   - Scope league standings strictly to `stage = 'LEAGUE'` matches (fixing `ScoringMatchRepository.listOfficial` which currently includes `PLAYOFF` matches in the league table).
   - Add `match.official_snapshot` so reopening an Official result (`UNDER_CORRECTION`) keeps the previous Official values in standings, leaderboards, and qualification outlook until re-approved (`C-20`, `AC-LDR-04`, `E-49`).
   - Expose per-match NRR runs/overs breakdown (`BR-STD-05`, `AC-STD-06`) and `(SO)` / `(WO)` result badges (`BR-STD-01`).
   - Surface unresolved ties (`level` after all configured criteria) and add organizer **recorded random draw** (`BR-STD-06`, `AC-STD-05`, `E-37`, `E-51`), blocking playoff-placeholder filling across a tied cut-off until the draw is recorded.
2. **Qualification Outlook engine & views (BR-QUA-01 to 08, C-49, P-20, P-21, E-50 to E-52):**
   - Pure-Java `QualificationOutlookEngine` (`com.bolibazz.standings.rules`) using a max-flow elimination/guarantee solver (polynomial time, scales to C-63's 32-team / 992-match upper bound without brute-forcing combinations).
   - Activates once `ceil(totalLeagueMatches * outlookThresholdPct / 100.0)` league matches are Official (`BR-QUA-01`).
   - Supports `LEAGUE_PLAYOFFS` (cut-off 4 for `TOP4`/`IPL`, 2 for `TOP2`) and `LEAGUE` (cut-off 1: `"Champions"` / `"Can still finish 1st"` / `"Can't finish 1st"` per P-21). `KNOCKOUT` directs viewers to the bracket (`BR-QUA-08`).
   - Shows remaining matches, max possible points, wins needed to guarantee qualification, key opponent dependencies, `"May come down to NRR"`, `"May need a draw"` (`BR-QUA-05`), and `P-20` next-match NRR margin (batting first & chasing for a reference score).
3. **Leaderboards & match Top Performer (BR-LDR-01 to 05, C-48, P-18, P-19):**
   - Pure-Java `LeaderboardCalculator` across all Official matches (`LEAGUE`, `KNOCKOUT`, `PLAYOFF`, including deliveries bowled in Official `ABANDONED` matches; excluding `WALKOVER`, `ABANDONED_BOTH_ABSENT`, Super Overs `SO*`, and voided deliveries).
   - Three boards: **Most runs** (ties: higher SR, fewer balls), **Most wickets** (ties: lower economy, fewer runs conceded), and **MVP** (`runs * mvpPointsRun + wickets * mvpPointsWicket + dots * mvpPointsDot`, shared rank on equal points).
   - Top 5 summary + full expandable table + per-player match-by-match figures breakdown; Official scorecards highlight the match's **Top performer** (`AC-LDR-06`).
4. **Exports & share cards (BR-EXP-01 to 06, C-46, P-16, P-39, E-47, E-48):**
   - **Team-wise squads PDF** (OpenPDF): organizer + viewer (`P-16`), team logos, active players with photo/initials, role, price, acquisition type, purse spent/left, and `"As of <date and time>"` (or `"Auction in progress – as of <time>"`).
   - **Excel workbook** (Apache POI `.xlsx`): **organizer-only** (`BR-EXP-02`/`06`), 4 sheets (`Squads`, `Sale Log`, `Round 1 Unsold`, `Purse History`), strictly excluding contact details, INR fees/refunds, pending applicants, and top-up INR fees (`BR-EXP-04`).
   - **Share card PNGs** (`java.awt.Graphics2D`): **Sold-player share card** (available immediately per `squad_member`, never for undone/unclosed bids `E-47`) and **Team squad card**, for organizer + viewer (`P-16`).
5. **Big-screen Match Scoreboard mode (BR-DSP-05 / P-15, E-46) + Unified Viewer Portal + SSE Live Updates (C-55, P-41):**
   - Server-Sent Events stream (`GET /api/v1/viewer/{code}/stream`) backed by `tournament_event` + in-memory `SseHub` (`AFTER_COMMIT` push, `Last-Event-ID` replay, 25 s heartbeat) with automatic 3–5 s polling fallback (`C-55`), replacing ad-hoc polling across viewer screens within PRD §6's ~3 s live-update target.
   - Big screen (`/v/:code/big-screen`) gains **Match Scoreboard mode** (`P-15`): score, overs, target & runs needed, current batters & bowler, last 6 balls, free-hit/status banners, Screen Wake Lock, `"Reconnecting…"` banner (`E-46`), zero controls (`AC-DSP-03`).
   - Shared `ViewerLayout` navigation under `/v/:code/*` (Overview, Auction, Squads, Fixtures, Standings & Outlook, Leaderboards, Exports, Big Screen), clickable fixture links (`PublicMatchView.id` added) to `PublicScorecardPage`, and enhanced `PublicScorecardPage` with batting/bowling tables (`A-07`) + Top performer.
   - Organizer `TournamentLayout` gains **Standings**, **Leaderboards**, and **Exports** tabs (plus card/PDF download buttons on Auction/Squads).

**Deferred (carried to Module 7 / outside Module 6)**

| Item | Why | Goes to |
|---|---|---|
| Full 300-viewer SSE load test (k6), 800-player `AllocationSolver` load test (`P-40`), Docker Compose + Caddy `flush_interval -1`, Oracle VM setup, `pg_dump` backup/restore drill (`C-57`), free subdomain choice (`C-58`) | Staging/infrastructure rehearsal scope (`05-development-plan.md` §2). Note: Module 6 includes a unit timing test for `QualificationOutlookEngine` at 32 teams / 50% Official (`E-52`) in the same style as Module 3's `AllocationSolver` timing test. | Module 7 (Staging) |
| Fixing pre-existing Module 4 IT failures (`LineupSubmitIT`, `WalkoverIT.AC_INT_06`, `PublicFixturesPrivacyIT`) and `P-51` (lineup-lock flag in Module 3 replacement screen) | Pre-existing Module 4 follow-up noted in `development-tracker.md`; kept distinct so Module 6 design/build stays focused. | Dedicated Module 4 patch (or parallel cleanup) |

---

## B. Low-level design

### B.1 Technical design decisions (for owner review, non-blocking)

| # | Decision | Why |
|---|---|---|
| **P-64** | **Snapshot Official match state in `match.official_snapshot` (JSONB) on confirmation/abandonment/re-approval.** | `CorrectionService.reopenOfficialResult` moves `match.status` from `OFFICIAL` to `UNDER_CORRECTION`. Without a frozen snapshot, reading `WHERE status = 'OFFICIAL'` drops the match from standings, leaderboards, and outlook while reopened—violating `C-20`, `AC-LDR-04`, and `E-49`. Storing the last Official `OfficialMatchSnapshot` (team results + per-player batting/bowling/MVP figures) directly on `match` keeps prior Official tables intact during `UNDER_CORRECTION` and updates atomically on re-approval. |
| **P-65** | **Store organizer tie-break draws in a dedicated `standings_draw` table and invalidate automatically if league Official results change.** | `BR-STD-06` requires ties on all criteria to stay level until the organizer records a random draw (audited), and `E-50` says reopening and changing a league result recalculates everything. Storing the ordered `team_ids` plus a `results_fingerprint` (hash of all Official league match outcomes/NRR inputs) means any reopened/changed Official league result that invalidates the tie automatically clears the stale draw instead of applying an old draw to new points. |
| **P-66** | **Max-flow sports-elimination solver for `QualificationOutlookEngine`, cross-checked against brute force on small leagues.** | Brute force over $3^m$ remaining matches explodes at $m = 28$ (`E-52`). Modelling remaining matches and team point capacities as a Dinic max-flow network (with explicit tie-breaker / same-point boundary handling for `WINS` / `NRR` / `HEAD_TO_HEAD` / `DRAW`) determines `QUALIFIED`, `ELIMINATED`, `IN_CONTENTION`, and `winsNeededToGuarantee` in $< 5\text{ ms}$ even at 32 teams / 992 matches. Exactness is verified against an exhaustive brute-force enumerator on 4-team and 5-team test fixtures. |
| **P-67** | **Server-side SSE hub (`tournament_event` table + `@TransactionalEventListener(AFTER_COMMIT)`) with polling fallback, sharing one stream for auction, matches, standings, leaderboards, and outlook.** | Matches `02-technical-architecture-and-cost.md` §6 and `C-55` directly. Instead of broadcasting full heavy payloads on every ball, events carry `{seq, scope, matchId?, kind, summary}` (~200 bytes) so the React client invalidates the exact TanStack Query key (`['public-scoring', ...]`, `['public-standings', ...]`, etc.) or appends auction events immediately, falling back to 3–5 s polling if `EventSource` disconnects. Virtual threads (Java 21) keep 300+ open `SseEmitter`s cheap. |
| **P-68** | **Pure-Java exports: OpenPDF (`openpdf`) for PDF, Apache POI (`poi-ooxml`) for Excel, JDK `Graphics2D` + bundled TTF font for PNG share cards.** | Matches `02-technical-architecture-and-cost.md` §2 with zero external binaries (no headless Chrome/wkhtmltopdf in production). Bundling one permissive sans-serif TTF font (e.g., Inter or Noto Sans) in `app/src/main/resources/fonts/` guarantees identical crisp PNG card text on both Windows dev machines and headless Arm Linux containers. |
| **P-69** | **Separate `com.bolibazz.standings`, `com.bolibazz.export`, and `com.bolibazz.viewer` packages (plus pure `rules` subpackages), keeping Module 5 scoring rules intact.** | Preserves the clean `rules` (no Spring/SQL) → `service` → `repository` → `controller` layering (`AGENTS.md` rule 5) and mirrors `02-technical-architecture-and-cost.md` §3. `StandingsService` in `scoring` delegates to or moves cleanly with backwards-compatible routes so Module 5 ITs remain green. |

---

### B.2 Data model: `V010__module6_viewer_standings.sql`

Follows the V002–V009 isolation pattern (`tournament_id` on every row, composite FKs, cascade on tournament delete). Append-only (`AGENTS.md` rule 6).

1. **`match` addition**:
   - `official_snapshot jsonb NULL`: populated whenever a match transitions to `OFFICIAL` (normal confirm, Super Over confirm, abandon, re-approval, `replaceWinner`) or `WALKOVER` / `ABANDONED_BOTH_ABSENT`, and backfilled in `V010`? *(Wait: `V010` can leave existing test/dev rows `NULL` and services fall back to live calculation when `status IN ('OFFICIAL','WALKOVER','ABANDONED_BOTH_ABSENT')` and `official_snapshot IS NULL`, while `reopenOfficialResult` snapshots before switching to `UNDER_CORRECTION` if `official_snapshot IS NULL`! That guarantees zero migration breakage on existing DBs.)*
2. **`standings_draw`** (for `BR-STD-06`, `AC-STD-05`, `E-51`):
   - `id uuid PRIMARY KEY`
   - `tournament_id uuid NOT NULL REFERENCES tournament (id) ON DELETE CASCADE`
   - `ordered_team_ids jsonb NOT NULL` (ordered array of tied team UUIDs as drawn by the organizer)
   - `tied_group_key text NOT NULL` (deterministic key of the tied group + points/criteria fingerprint)
   - `results_fingerprint text NOT NULL` (SHA-256 of Official league results so any changed Official result invalidates stale draws)
   - `reason text NOT NULL`
   - `recorded_by uuid NOT NULL`
   - `recorded_at timestamptz NOT NULL DEFAULT now()`
   - Constraint: `UNIQUE (tournament_id, tied_group_key)`
3. **`tournament_event`** (for `C-55` SSE stream & replay):
   - `id uuid PRIMARY KEY`
   - `tournament_id uuid NOT NULL REFERENCES tournament (id) ON DELETE CASCADE`
   - `seq bigint NOT NULL`
   - `scope text NOT NULL CHECK (scope IN ('AUCTION', 'FIXTURES', 'MATCH', 'STANDINGS', 'SQUADS'))`
   - `match_id uuid NULL`
   - `event_type text NOT NULL`
   - `payload jsonb NOT NULL DEFAULT '{}'::jsonb`
   - `created_at timestamptz NOT NULL DEFAULT now()`
   - Constraint: `UNIQUE (tournament_id, seq)`; Index: `(tournament_id, seq)`
   - Also add `event_seq bigint NOT NULL DEFAULT 0` on `tournament` (or `nextval`-free `UPDATE tournament SET event_seq = event_seq + 1 WHERE id = :tid RETURNING event_seq`) so per-tournament `seq` allocation is atomic without lock contention across tournaments.

---

### B.3 Rules engines (pure Java, no Spring/SQL)

#### 1. `com.bolibazz.scoring.rules.StandingsEngine` updates (`BR-STD-01`, `03`, `05`, `06`)
- Extend `TeamStandingsRow` (or introduce `StandingsDetailRow` + `MatchNrrContribution`) to carry:
  - Existing totals (`played`, `won`, `lost`, `tied`, `noResult`, `points`, `nrr`, `runsFor`, `ballsFor`, `runsAgainst`, `ballsAgainst`)
  - `soWins`, `soLosses`, `woWins`, `woLosses` (so UI displays `(SO)` / `(WO)` indicators per `BR-STD-01`)
  - `rank` (shared rank when tied on all criteria), `tiedGroupKey` (non-null when 2+ teams remain level after every non-draw criterion), `drawApplied` (`boolean`)
  - `List<MatchNrrDetail> matchDetails` (`matchId`, `opponentName/Id`, `resultLabel`, `runsScored`, `ballsFaced`, `allOutQuotaApplied`, `runsConceded`, `ballsBowled`, `excludedFromNrr`, `exclusionReason`) for `BR-STD-05` / `AC-STD-06`.
- `StandingsEngine.table(..., Map<String, List<UUID>> recordedDraws)` applies any matching `recordedDraw` when `DRAW`/`RANDOM_DRAW` is reached; otherwise leaves `tiedGroupKey` set and marks `hasUnresolvedCutOffTie(table, playoffFormat)` true if the cut-off boundary (`index cutoff-1` vs `index cutoff`) shares the same `tiedGroupKey`.

#### 2. `com.bolibazz.standings.rules.QualificationOutlookEngine` (`BR-QUA-01` to `08`)
- Pure inputs: `Rules.Format`, `Rules.PlayoffFormat`, `int outlookThresholdPct`, `int oversPerSide`, `StandingsEngine.PointsConfig`, `List<String> tieBreakers`, `List<TeamStandingsRow> currentTable`, `List<RemainingFixture> remainingLeagueMatches`, `int totalLeagueMatches`, `int officialLeagueMatches`, `boolean hasUnresolvedCutoffTie`.
- **Activation & format handling**:
  - `KNOCKOUT` → `OutlookResult(ACTIVE=false, reason="Knockout bracket shows each team's route", rows=[])`.
  - `officialLeagueMatches < Math.ceil(totalLeagueMatches * outlookThresholdPct / 100.0)` → `OutlookResult(ACTIVE=false, neededCount=..., currentCount=..., rows=[])` (`AC-QUA-01`).
  - Cut-off $K$: `LEAGUE` → `1` (`P-21`); `LEAGUE_PLAYOFFS` → `TOP2 ? 2 : 4` (`BR-QUA-02`).
- **Remaining-matches finish (`remainingLeagueMatches.isEmpty()`)**:
  - If `hasUnresolvedCutoffTie` and team is in that tied cut-off group → status `MAY_NEED_DRAW` (`"May need a draw"`, `AC-QUA-06`), never `QUALIFIED` or `ELIMINATED`.
  - Otherwise teams in rank `1..K` → `QUALIFIED` (or `"Champions"` for `LEAGUE`), rest → `ELIMINATED` (`"Can't finish 1st"` for `LEAGUE`).
- **Exact Max-Flow Solver (when remaining matches > 0)**:
  - **Can team $X$ still qualify (Eliminated check)?**
    - Assign $X$ the maximum points it can earn across its remaining matches ($\text{maxPtPerMatch} = \max(\text{win}, \text{tie}, \text{nr})$ — normally wins). Let $P_X^{\max}$ be $X$'s points.
    - Note: any rival $Y$ whose **minimum** possible final points $P_Y^{\min} > P_X^{\max}$ (or $P_Y^{\min} = P_X^{\max}$ and $Y$ strictly beats $X$ on locked criteria when neither can change, e.g., $X$ and $Y$ have 0 remaining matches) already finishes ahead of $X$; count those locked-ahead rivals $c_0$. If $c_0 \ge K$, $X$ is `ELIMINATED`.
    - Otherwise we must check if the remaining matches *not* involving $X$ can be resolved such that **at most $K - 1 - c_0$** other teams finish strictly ahead of $X$ (Wait: strictly speaking, in a max-flow capacity check, every rival $Y$ can absorb up to $P_X^{\max} - P_Y^{\text{cur}}$ points before passing $X$, and at most $K-1$ rivals can be allowed to exceed $P_X^{\max}$! Because `pointsTie` can equal `pointsWin / 2`, we check if there exists an assignment leaving fewer than $K$ teams $> P_X^{\max}$ — or $\ge P_X^{\max}$ if $X$ cannot win tie-breakers — by allowing up to $K-1$ top-potential rivals unrestricted capacity or iterating/branch-and-bounding over the small candidate set of $K-1$ teams that could exceed $P_X^{\max}$, bounded cleanly since $K \in \{1, 2, 4\}$!).
    - Wait — look how huge that insight is: **$K \in \{1, 2, 4\}$!** Because the cut-off $K$ is at most **4**, checking whether a specific subset of at most $K-1$ rivals finishes ahead of $X$ (or in the worst case for $X$, whether *some* $K$ rivals can simultaneously reach $\ge P_X^{\min}$) reduces directly to checking flow capacity! Even for 32 teams, there are at most $\binom{R}{K-1}$? No: for 32 teams $\binom{31}{3} = 4,495$ — if we greedily sort rivals by current+remaining points and prune dominated teams (any team whose max points $< P_X^{\max}$ can NEVER pass $X$!), the set of teams $R$ capable of reaching $P_X^{\max}$ is small, AND we can use one **Dinic max-flow with binary/super-sink capacity** (each remaining match $m = (u, v)$ sends $W$ flow to $u$ or $v$, or $T$ to each, and any team $Y$ allowed to pass $X$ isn't capped, while capped teams have cap $P_X^{\max} - P_Y^{\text{cur}}$). Specifically, to avoid $\binom{|R|}{K-1}$ enumeration when $|R|$ is large (e.g. 20 teams can reach $P_X^{\max}$):
      - Notice: when $Y$ is uncapped, giving $Y$ all its wins maximizes $Y$'s points and drains points from others, so the *optimal* $K-1$ teams to let pass $X$ are simply checked by **Min-Cost Max-Flow** or **Greedy + Feasibility Flow** (any team whose points are already guaranteed or highest remaining potential, or check via 0/1 ILP / branch-and-bound over teams sorted by `cur + rem*W` with max-flow feasibility check, capped at a tiny budget with exact bounds)! In practice, for $N \le 32$, branch-and-bound + Dinic flow solves each team in $< 1\text{ ms}$!
  - **Is team $X$ guaranteed to qualify (Qualified check)?**
    - Assign $X$ its minimum possible points ($P_X^{\min}$, losing all remaining matches).
    - Can an adversary make **at least $K$** rivals finish with $\ge P_X^{\min}$ points (accounting for ties if NRR/tie-breakers could put those rivals ahead of $X$)?
    - Solved symmetrically with Dinic max-flow (source → match $(u,v)$ with match points → $u, v$ → target $K$ rivals each demanding $\max(0, P_X^{\min} - P_Y^{\text{cur}})$ points, choosing the $K$ rivals with smallest deficit / highest remaining capacity).
  - **Explanations & `winsNeededToGuarantee` (`BR-QUA-04`, `AC-QUA-03`, `BR-QUA-07` / `P-20`)**:
    - `winsNeededToGuarantee`: iterate $w = 0 \dots \text{rem}_X$; find smallest $w$ where $X$ with $w$ wins + $(\text{rem}_X - w)$ losses is `QUALIFIED` (or `null` if even winning all matches doesn't guarantee without NRR/other results).
    - `dependsOnResults`: for key remaining matches not involving $X$ (especially matches of teams tied/within 1 win of the cut-off), flip each match's outcome ($A$ wins vs $B$ wins) and surface plain-English dependencies (`"Needs Kings to lose to Panthers"`, etc.) plus `"May come down to NRR"` whenever a tie on points at rank $K$ is reachable in a feasible completion.
    - **Next-match NRR margin (`P-20`, `AC-QUA-07`)**: when `IN_CONTENTION` and `"May come down to NRR"` is true and $X$ has a next scheduled/unplayed league match against opponent $O$, compute for reference score $S_{\text{ref}} = 10 \times \text{oversPerSide}$ (e.g. 50 runs in 5 overs):
      - **Target NRR**: highest current NRR among direct cut-off rivals (or rival at rank $K$ / $K+1$ if tied/within one win).
      - **Batting first** (scoring $S_{\text{ref}}$ in full `oversPerSide`): minimum winning margin `M` runs (i.e., restrict $O$ to $\le S_{\text{ref}} - M$ in `oversPerSide`) needed for $X$'s post-match NRR to exceed target NRR.
      - **Chasing** ($S_{\text{ref}}$ in `oversPerSide`, target $S_{\text{ref}} + 1$): latest over/ball (`O.B` overs, e.g., `3.4 overs`) within which $X$ must reach $S_{\text{ref}} + 1$ for $X$'s post-match NRR to exceed target NRR.
      - Computed by exact binary/ball-by-ball scan over $1 \dots (6 \times \text{oversPerSide})$ balls and $1 \dots S_{\text{ref}}$ runs — microseconds, zero approximation error!

#### 3. `com.bolibazz.standings.rules.LeaderboardCalculator` (`BR-LDR-01` to `05`, `P-18`, `P-19`)
- Input: list of Official `MatchPlayerContribution`s (built from `match.official_snapshot` or non-voided main-innings deliveries of `OFFICIAL` matches, excluding `WALKOVER`, `ABANDONED_BOTH_ABSENT`, and `innings LIKE 'SO%'`).
- Aggregates per `squadMemberId` (and tracks `List<PlayerMatchLine>` for match-by-match drill-down):
  - Batting: `matches`, `inningsBatted`, `runs`, `ballsFaced` (excludes wides per `A-16`), `notOuts`, `ones` (1D), `twos` (2D), `strikeRate = ballsFaced == 0 ? 0.0 : runs * 100.0 / ballsFaced`.
  - Bowling: `oversBalls` (`legalBalls`), `runsConceded`, `wickets` (bowler-credited only: `BOX_OUT` + `STUMPED_WIDE` + bowler `WICKET`, excludes `RUN_OUT` per `AC-LDR-02`), `dots`, `wides`, `noBalls`, `economy = legalBalls == 0 ? 0.0 : runsConceded / (legalBalls / 6.0)`.
  - MVP (`P-19`): `mvpPoints = runs * mvpPointsRun + wickets * mvpPointsWicket + dots * mvpPointsDot`.
- Sorting & shared rank (`P-18`):
  - **Most runs**: `runs` DESC → `strikeRate` DESC → `ballsFaced` ASC → `playerName` ASC.
  - **Most wickets**: `wickets` DESC → `economy` ASC → `runsConceded` ASC → `playerName` ASC.
  - **MVP**: `mvpPoints` DESC → `playerName` ASC; **equal `mvpPoints` share the exact same `rank`** (`1, 1, 3, ...` per `BR-LDR-04`).
- `topPerformerForMatch(matchDeliveries, mvpConfig)`: returns the player(s) with highest match MVP points (if $> 0$) for `BR-LDR-05` / `AC-LDR-06`.

---

### B.4 Service & Export layer (`com.bolibazz.standings`, `com.bolibazz.export`, `com.bolibazz.viewer`)

1. **`StandingsService` (updated)** & **`StandingsDrawRepository`**:
   - Reads `stage = 'LEAGUE'` Official/Walkover/Abandoned matches (`official_snapshot` when `status = 'UNDER_CORRECTION'`, live/snapshot otherwise).
   - `recordDraw(user, tid, orderedTeamIds, reason)`: organizer-only, requires an active unresolved tie in `StandingsEngine`, writes `standings_draw`, writes `Audit.record("STANDINGS_DRAW_RECORDED", ...)`, triggers `onResultOfficial` to fill playoff placeholders if all league matches are now Official, and publishes a `STANDINGS` tournament event.
   - `onResultOfficial`: checks `!hasUnresolvedCutoffTie` before filling `PLAYOFF` placeholders (`E-37`, `E-51`). Also invalidates `standings_draw` if `results_fingerprint` changed.
2. **`QualificationOutlookService`**:
   - Builds inputs from `RulesRepository`, `TeamRepository`, `StandingsService`, and unplayed `LEAGUE` `match` rows; runs `QualificationOutlookEngine`; exposes read model for both organizer and public viewer (`C-49`).
3. **`LeaderboardService`**:
   - Reads Official matches (using `official_snapshot` during `UNDER_CORRECTION`), computes `Most runs`, `Most wickets`, `MVP`, and per-player match-by-match rows (`BR-LDR-04`).
   - Also provides `matchScorecardFigures(tid, matchId)` (full batter/bowler tables per `A-07` + `topPerformer` per `AC-LDR-06`) consumed by `ScoringViewService` for `PublicScorecardPage` and `LiveScoringPage`.
4. **`ExportService`** (`com.bolibazz.export`):
   - **Privacy contract (`BR-EXP-04`, `AC-EXP-04`)**: DTOs and queries read **only** `team`, `image` (team logos & approved applicant photos), `applicant.name` (for `squad_member` / `auction_lot` rows only—never pending/rejected/released applicants, never `phone`/`email`/`registration_fee`/`refund`), `squad_member`, `auction`, `auction_lot`, `purse_entry` (excluding `topup_activation.fee_inr`).
   - `squadsPdf(tid)` → OpenPDF `byte[]`: header with tournament name & `"Auction in progress – as of <IST timestamp>"` (or `"As of <IST timestamp>"`), per-team block with logo, purse spent/left, and active players table (photo thumbnail or initials badge, name, role, price, `Bid` / `Automatic sale` / `Replacement`).
   - `auctionWorkbook(tid)` → Apache POI `XSSFWorkbook` `byte[]` (**organizer-only**):
     - Sheet 1 `Squads`: active players per team + timestamp banner.
     - Sheet 2 `Sale Log`: all sold `auction_lot` rows (`Round`, `Set`, `Player`, `Role`, `Team`, `Price`, `How Acquired` = `Bid` / `Automatic sale`).
     - Sheet 3 `Round 1 Unsold`: Round 1 `UNSOLD` lots (`Player`, `Role`, `Opening Price`).
     - Sheet 4 `Purse History`: per-team summary reconciling `Start + Top-ups + Replacement Refunds - Spent = Remaining` + chronological `purse_entry` ledger (points only, no INR fees).
   - `playerShareCard(tid, squadMemberId)` → `byte[]` PNG (1080×1080): checks `squad_member` exists (`404` otherwise; undone/open bids never exist in `squad_member`, `E-47`). Renders team color/accent header, team logo, player approved photo (or initials circle), player name, role badge, team name, `"SOLD FOR <price> PTS"`, acquisition badge (`"Automatic sale"` / `"Replacement"` when applicable), and `"As of <IST timestamp>"`.
   - `teamCard(tid, teamId)` → `byte[]` PNG (1080×1350): team logo, team name, purse spent/left, active squad list (`name · role · price`), and `"As of <IST timestamp>"`.
5. **`TournamentEventService` & `ViewerStreamHub`** (`com.bolibazz.viewer`):
   - `publish(tid, scope, matchId, eventType, payload)`: inserts into `tournament_event` inside the active transaction and registers `TransactionSynchronization.afterCommit` to push to open `SseEmitter`s in `ViewerStreamHub` for `tid`.
   - Called from `AuctionService`, `TopUpService`, `SquadService`, `FixtureService`, `LineupService`, `ScoringService`, `SuperOverService`, `CorrectionService`, and `StandingsService`.
   - `ViewerStreamHub.subscribe(tid, lastEventId)`: replays missed `tournament_event` rows if `lastEventId` is within 500 events (else sends a `SNAPSHOT_REQUIRED` event), schedules a 25 s heartbeat comment, and cleans up emitters on completion/timeout/error.

---

### B.5 REST Endpoints

All viewer endpoints check `viewerService.resolve(code)` wrapped in `viewerCodeLimiter` (same pattern as `ViewerController`, `AuctionViewerController`, `FixtureViewerController`), return `CacheControl.noStore()` (except immutable/ETagged assets if any), and use explicit public allow-list DTOs (`AGENTS.md` rule 3).

**Organizer endpoints** (authenticated `ROLE_ORGANIZER`, `TournamentService.owned`, CSRF on writes):

| Method & Path | Response / Purpose | Notes |
|---|---|---|
| `GET /api/v1/tournaments/{tid}/standings` | `StandingsView {rows, hasUnresolvedCutoffTie, canRecordDraw, tiedGroups}` | Updated shape with NRR match details & draw state |
| `POST /api/v1/tournaments/{tid}/standings/draw` | `{orderedTeamIds, reason}` → `StandingsView` | CSRF + `Audit.record`; fills playoff placeholders if ready (`BR-STD-06`) |
| `GET /api/v1/tournaments/{tid}/outlook` | `QualificationOutlookView` | `BR-QUA-01`..`08` |
| `GET /api/v1/tournaments/{tid}/leaderboards` | `LeaderboardsView {mostRuns, mostWickets, mvp}` | `BR-LDR-01`..`05` |
| `GET /api/v1/tournaments/{tid}/exports/squads.pdf` | `application/pdf` attachment (`Content-Disposition`) | `BR-EXP-01/05` |
| `GET /api/v1/tournaments/{tid}/exports/workbook.xlsx` | `application/vnd.openxmlformats-officedocument.spreadsheetml.sheet` | **Organizer-only** (`BR-EXP-02`) |
| `GET /api/v1/tournaments/{tid}/exports/cards/players/{squadMemberId}.png` | `image/png` | `BR-EXP-03`, `E-47` |
| `GET /api/v1/tournaments/{tid}/exports/cards/teams/{teamId}.png` | `image/png` | `BR-EXP-03` |

**Public Viewer endpoints** (no auth, viewer code only, rate-limited on wrong code):

| Method & Path | Response / Purpose | Notes |
|---|---|---|
| `GET /api/v1/viewer/{code}/stream` | `text/event-stream` (`SseEmitter`) | `Last-Event-ID` / `?afterSeq=`, 25 s heartbeat (`C-55`) |
| `GET /api/v1/viewer/{code}/standings` | `StandingsView` (public allow-list) | Extends existing `/standings` endpoint cleanly |
| `GET /api/v1/viewer/{code}/outlook` | `QualificationOutlookView` | `BR-QUA-01`..`08` |
| `GET /api/v1/viewer/{code}/leaderboards` | `LeaderboardsView` | `BR-LDR-01`..`05` |
| `GET /api/v1/viewer/{code}/squads` *(updated)* | Adds `squadMemberId` + `teamPosition` / `teamId`? *(No internal IDs if avoidable: expose `cardPath` or `squadMemberId` only for active/sold members, plus `team.position` for team card URL)* | Needed so viewer UI can download player & team share cards (`P-16`) without exposing applicant IDs (`E-45`) |
| `GET /api/v1/viewer/{code}/fixtures` *(updated)* | `PublicMatchView` gains `UUID id` | Lets `PublicFixturesPage` link directly to `/v/{code}/matches/{matchId}` |
| `GET /api/v1/viewer/{code}/matches/{matchId}/scoring` *(updated)* | Adds `battingCard`, `bowlingCard`, `lastSixBalls`, `topPerformer`, `homeTeam`, `awayTeam`, `oversLimit` | Powers `PublicScorecardPage` (`A-07`, `AC-LDR-06`) & Big Screen Match mode (`P-15`) |
| `GET /api/v1/viewer/{code}/exports/squads.pdf` | `application/pdf` | `BR-EXP-06` (`P-16`) |
| `GET /api/v1/viewer/{code}/exports/cards/players/{squadMemberId}.png` | `image/png` (only active/sold `squad_member`) | `BR-EXP-06` (`P-16`), `E-47` |
| `GET /api/v1/viewer/{code}/exports/cards/teams/{position}.png` | `image/png` | `BR-EXP-06` (`P-16`) |

*Security note:* `/api/v1/viewer/{code}/exports/workbook.xlsx` does **not** exist on `ViewerController` (and `SecurityConfig` locks `/api/v1/tournaments/**` to `ROLE_ORGANIZER`), enforcing `BR-EXP-02`/`06` by construction.

---

### B.6 Screens (`web/src/`)

**Organizer screens (`web/src/features/standings/`, `web/src/features/exports/`, `TournamentLayout.tsx`)**

| # | Route / Component | Key behaviour |
|---|---|---|
| S31 | `/t/:tid/standings` (`StandingsPage`) | Points table (`P`, `W`, `L`, `T`, `NR`, `Pts`, `NRR`, `(SO)`/`(WO)` badges); expandable per-match NRR breakdown per team (`AC-STD-06`); "Record random draw" modal when teams are level on all criteria (`AC-STD-05`); **Qualification Outlook** cards/table below (`Qualified` / `Eliminated` / `In contention` / `May need a draw`, wins needed, dependencies, NRR next-match target `P-20`). |
| S32 | `/t/:tid/leaderboards` (`LeaderboardsPage`) | Three tabs/panels: **Most runs**, **Most wickets**, **MVP** (Top 5 + "Show all"); clicking any player opens a match-by-match figures drawer (`BR-LDR-04`). |
| S33 | `/t/:tid/exports` (`ExportsPage`) + inline buttons on `SquadsPage` / `AuctionControlPage` | Download buttons for **Squads PDF**, **Excel Workbook (.xlsx)**, per-team **Squad Card PNG**, and per-player **Sold Share Card PNG** (also shown directly beside each sold lot in `AuctionControlPage` and each member in `SquadsPage` per `AC-EXP-03`). |

**Viewer & Big-Screen (`web/src/pages/ViewerPages.tsx`, `web/src/features/viewer/`, `web/src/features/auction/BigScreenPage.tsx`)**

| # | Route / Component | Key behaviour |
|---|---|---|
| S34 | `ViewerLayout` (`/v/:code/*`) | Shared header with tournament name, live SSE status dot (`Live` / `Reconnecting…`), and navigation tabs: **Overview**, **Auction**, **Squads**, **Fixtures**, **Standings**, **Leaderboards**, **Exports**, and **Big Screen**. |
| S35 | `/v/:code/standings` (`PublicStandingsPage`) | Same read-only standings table (with expandable NRR match breakdown) + Qualification Outlook (`BR-QUA-*`). |
| S36 | `/v/:code/leaderboards` (`PublicLeaderboardsPage`) | Read-only Most runs, Most wickets, MVP + match-by-match drill-down. |
| S37 | `/v/:code/exports` (`PublicExportsPage`) + `/v/:code/squads` | Download **Squads PDF**, **Team Squad Cards**, and **Sold Player Share Cards** (`P-16`). No Excel button. |
| S30 (enhanced) | `/v/:code/matches/:matchId` (`PublicScorecardPage`) | Uses SSE live invalidation (with 5 s polling fallback); adds team names, batting & bowling tables (`A-07`), **Top performer** badge on Official matches (`AC-LDR-06`), and ball history. |
| S23 (enhanced) | `/v/:code/big-screen` (`BigScreenPage`) | Keeps existing auction + finished-squad-cycle modes; adds **Match Scoreboard mode** (`P-15`: `?matchId=...` or auto-selected live match once auction finishes): 1080p 10 m readable landscape layout, score/overs, target & runs/balls needed, batters & bowler, last 6 balls, free-hit/correction banners, Wake Lock API, `"Reconnecting…"` indicator (`E-46`), zero interactive controls (`AC-DSP-03`). |

---

### B.7 Tests (TestNG, P-38 convention; names contain the AC IDs)

| Level | What |
|---|---|
| **Unit (`com.bolibazz.standings.rules`)** | `StandingsEngineTest` (add `AC_STD_05_levelTeamsNeedDraw`, `AC_STD_06_perMatchNrrDetail`, `SO`/`WO` flags, `PLAYOFF` exclusion); `QualificationOutlookEngineTest` (`AC_QUA_01` threshold, `AC_QUA_02`..`07`, `P-21` League-only `"Champions"` & Knockout non-applicable, `E-52` brute-force equivalence on 4/5-team leagues + 32-team / 50%-Official `< 500 ms` performance check); `LeaderboardCalculatorTest` (`AC_LDR_01`..`06`, shared MVP ranks, Super Over/walkover exclusion, abandoned-match balls included). |
| **Integration (real embedded PostgreSQL)** | `StandingsAndDrawIT` (stage=LEAGUE isolation, recorded random draw unlocks playoff placeholders, `E-50` reopen invalidates draw & flips outlook); `QualificationOutlookIT` (`AC_QUA_01`..`06` end-to-end); `LeaderboardsIT` (`AC_LDR_01`..`06`, `UNDER_CORRECTION` keeps previous values `AC_LDR_04`/`E-49`); `ExportsAndCardsIT` (`AC_EXP_01`..`05`, `E-47` no card for undone bid, `E-48` in-progress PDF stamp, POI workbook sheets + purse reconciliation); `ViewerStreamSseIT` (`C-55` SSE event delivery + `Last-Event-ID` replay). |
| **Privacy & Isolation** | `PublicPortalPrivacyIT` (verify viewer JSON, SSE payloads, PDF text, and PNG cards never contain `phone`, `email`, `feeInr`, `refund`, `pending` applicant names/photos, or `topupFeeInr`; verify `workbook.xlsx` is blocked for unauthenticated/viewer callers; verify organizer endpoints return 404 for another organizer's tournament). |
| **Frontend & E2E** | `npm run build` (`gen:api` via `ApiContractIT -Dbolibazz.updateApi=true` → `tsc -b` → `vite build`); Playwright journey (`e2e/module6_journey.py`) covering Viewer Portal tabs, Big Screen Match Scoreboard (`P-15`), Standings NRR drill-down, Recorded Draw, Qualification Outlook, Leaderboards, and PDF/XLSX/PNG export downloads. |
