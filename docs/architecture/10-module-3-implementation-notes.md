# BoliBazz – Module 3 Implementation Notes (auction and squads)

Version: 1.0
Date: 2026-12-14
Status: Built and manually verified against a live server; **awaiting the owner's review** (not yet accepted, not deployed anywhere).
Implements: [09 module 3 LLD](09-module-3-auction-and-squads-lld.md).

---

## 1. What is built

| Area | LLD |
|------|-----|
| Rules engine: `AllocationSolver` (exact DFS feasibility/allocation search, memoized, budgeted), `BidRules`, `AuctionDraw` | §4, §5 |
| Flyway `V007`: `auction`, `auction_lot`, `auction_bid`, `squad_member`, `purse_entry`, `topup_activation`, `auction_event` | §6 |
| Service layer: `AuctionService` (start/next/bid/undo/close), `TopUpService`, `SquadService`, `AuctionViewService` | §6, §7 |
| Controllers: `AuctionController`, `SquadController`, `AuctionViewerController` | §8 |
| Screens S18–S23: Auction control, History, Squads, Replacement dialog, public Viewer auction, Big screen | §8 |
| Draw by role set, per-round; final round falls back to a random allocation among the remaining pool (BR-RND-05) when no further bidding is possible | §5 |
| Undo last active bid; close a lot as Sold (highest bidder) or Pass (no bid) | §6 |
| Purse accounting per team: start, top-ups, spent, refunded, left | §7 |
| Public, read-only viewer summary and big screen; big screen cycles each team's squad every 10s once FINISHED (BR-DSP-04); no organizer controls exposed (AC-DSP-03) | §8 |

## 2. Decisions resolved this session

| # | Decision | Where recorded |
|---|----------|----------------|
| C-68 | Top-ups credit only the requesting team as a paid penalty, not every team equally — supersedes part of C-05/BR-TOP-02 | `decision-log.md`, `02-business-rules.md`, `05-acceptance-criteria.md` |

## 3. Bugs found and fixed this session

| # | Bug | Found by | Fix |
|---|-----|----------|-----|
| 1 | `AllocationSolver.randomAllocation` (BR-RND-05, final-round random draw) conflated "search budget exhausted" with "no allocation exists" into one `Optional.empty()`, so a budget timeout surfaced as a false `ALLOCATION_BUG` 500 instead of a retryable/distinct condition | `/ponytail-review` (scoped to new Module 3 code) | Retries up to 3× on budget exhaustion; raises a new `SolverBudgetExceeded` → 422 `SOLVER_BUDGET` only if every retry still exhausts budget. Genuine infeasibility (no exception, `found == false`) still returns `Optional.empty()` immediately, not retried |
| 2 | Big screen's banner logic dropped all but the first bannerable event per 2s poll tick, so a burst (several automatic sales in one tick) silently lost all but one banner | `/ponytail-review` | Queues every bannerable event from a tick instead of taking just the first, and cycles through the queue one at a time (3s each) |
| 3 | `AuctionHistoryPage` (organizer history, S19) fetched a single `?limit=500` page with no way to see more, so at the documented 800-player max the view could silently truncate | `/ponytail-audit` (whole-repo) | Pages through with a "Load more" button using the same `afterSeq` cursor convention the viewer screens already use |
| 4 | Every bid and every organizer/public history read 500'd: `AuctionBidRepository.highestActive`, `AuctionEventRepository.listAfter` and `listPublicAfter` built their SQL as `"""..."" + COLS + """..."""` — Java text blocks strip *trailing* whitespace per line, so the join had no space, producing the literal SQL `SELECTid, ...` and `...undone_byFROM auction_bid`, a Postgres syntax error | Live manual E2E run (first real bid attempt against a real server) | Switched all three to the same safe single-line `"SELECT " + COLS + " FROM ..."` concatenation already used everywhere else in both repositories |

Bug 4 is the most significant: bugs 1–3 were caught by static review before any live run; bug 4 could only
surface by actually calling the endpoint against a real database, which is exactly why the loopback-socket
environment issue (resolved this session via `netsh winsock reset` + reboot) had been blocking real verification
of this module.

## 4. Test evidence

- Rules engine unit tests: 16/16 passing (`AllocationSolverTest` 9, `BidRulesTest` 7), re-verified after each fix above.
- Frontend: `tsc -b` and `npm run build` pass clean.
- Integration tests (`AuctionFlowIT`, `TopUpIT`, `PostAuctionWithdrawalIT`, `PublicAuctionPrivacyIT`,
  `AuctionCascadeDeleteIT`) exist but were not re-run as part of this session's automated suite pass — they were
  written and compile, but the full `mvnw verify` run against the now-fixed code has not been confirmed in this
  session. Do this before owner sign-off.
- **Live manual E2E verification** (this session, 2026-12-14): a real tournament, seeded through the real API
  (register → verify-payment → approve), driven through the actual browser UI for the full auction flow — start,
  bid (both teams), undo, close/sell, repeat through all 4 players and 2 rounds' worth of role sets, finish — then
  Squads, History, Viewer and Big screen all checked against the live server. Details and screenshots:
  [docs/demo/module-3](../demo/module-3/README.md).

## 5. How to review

1. `.\mvnw.cmd -pl app -am spring-boot:test-run` → <http://localhost:8080>.
2. Create a tournament → **Setup**: a small format (e.g. Knockout, 2 teams × 2 players) fills and finishes fast.
3. Register and approve enough players to fill the pool.
4. **Auction** → **Start auction**, bid, undo, close, repeat to FINISHED.
5. **Squads**, **History**, and (via the viewer code) **Viewer**/**Big screen** — confirm correctness and that
   nothing private leaks to the public screens.
6. `.\mvnw.cmd verify` — confirm the full suite, including the Module 3 integration tests, passes end to end.

## 6. Known gaps, left open on purpose

- No scripted Playwright journey for Module 3 yet (unlike `e2e/journeys/module2_journey.py` for Module 2) — this pass was
  a manual, one-action-at-a-time verification. Worth adding for regression coverage, especially since it's what
  caught bug 4 above; a static review alone did not.
- The 800-player load/timing test (P-40, deferred from this module's design pass) is still outstanding — the
  `AuctionHistoryPage` pagination fix (bug 3) was reasoned from the documented max, not load-tested.
- `mvnw verify`'s full Module 3 integration-test pass (`AuctionFlowIT` etc.) against the now-fixed repositories
  has not been re-confirmed in this session; do this before sign-off.
- Replacement (mid-auction and post-auction) and top-up activation exist in the service/API layer per the LLD
  but were not exercised in this session's live E2E pass (the mini-auction fixture used `topupMax = 0`); worth a
  follow-up manual pass with top-ups enabled before accepting the module.
