# BoliBazz – Module 2 Implementation Notes (registration and payments)

Version: 1.0
Date: 2026-12-13
Status: Built and tested; **awaiting the owner's review** (not yet accepted, not deployed anywhere).
Implements: [07 module 2 LLD](07-module-2-registration-and-payments-lld.md).

---

## 1. What is built

| Area | LLD |
|------|-----|
| Public registration form at `/r/{token}` (name, phone, declared skills, optional helper flag, optional/required photo) | §5, §6 |
| Cash payment verification, separate from submission and from approval (C-67: payment required before approval, no exceptions) | §4, §6 |
| Approval with exactly one auction role, gated on declared skills and on `PoolFeasibilityChecker` (pool-full, role-maximum, role-minimum-at-risk) | §5, §6 |
| Price groups: assign at approval, change pre-auction, locked once the auction starts (BR-APP-08) | §5, §6 |
| Two distinct closing states (P-35): **Rejected** (unpaid, no refund) and **Released** (paid but not needed, refunded) | §6 |
| Pre-auction **withdrawal** of an already-approved player, refunded, blocked once the auction has started | §6 |
| Refunds: proposed amount from the tournament's refund policy, organizer can override with a reason, recorded once per request (idempotent) | §7 |
| Replacement list: paid, role-eligible applicants left over once the pool is full | §6 |
| Organizer-only private data: phone numbers, pending applications, refunds never reachable from any viewer-facing endpoint | §2, §6 |
| Approved applicant's photo becomes viewer-visible only after approval; rejected/released/withdrawn photos stay private (E-45) | §6 |
| Setup screen gained the three Module 2 rules that had no control before this session: registration fee (already there), **photo required**, and the **refund policy** for a pre-auction withdrawal and for releasing a paid-but-unapproved player | §3, this session |
| Screens S11–S17: public registration form + confirmation; organizer Applicants list with status filter, pool banner, approve/edit/close dialogs, and a refunds ledger | §8 |
| TestNG alongside the existing JUnit 5 suite (P-38), one Surefire run, no separate provider configuration needed | this session |
| Bruno collection extended with a module-2 leg; a real-browser Playwright demo (`e2e/journeys/module2_journey.py`) | this session |

## 2. Decisions resolved this session

| # | Decision | Where recorded |
|---|----------|----------------|
| C-67 | Payment must be verified before approval, no exceptions (was Proposed – A-02) | `decision-log.md`, BR-REG-03, AC-REG-02 |
| P-35 | Reject and release are two distinct terminal states, not one "close" action | `07-module-2-registration-and-payments-lld.md` |
| P-36 | Payment-verify/release/withdraw/reject are idempotent by domain state (re-check the row's current status), not by an `Idempotency-Key` header – that header is reserved for *creates* | same |
| P-37 | Replacement **after** a sale (mid-auction or post-auction) is out of scope for Module 2; this module only covers the pre-auction replacement list | same |
| P-38 | Module 2's new tests are TestNG; Module 1's existing tests stay JUnit 5 | ponytail clarifying question, this session |

## 3. Technical choices (no business rule changed)

| # | Choice | Why |
|---|--------|-----|
| T-9 | TestNG runs via Surefire's own JUnit Platform bridge (Surefire 3.6+): adding `org.testng:testng` as a test dependency is the *entire* change needed. No second `<execution>`, no `<provider>` parameter, no `surefire-testng`/`surefire-junit-platform` plugin dependency. | The originally planned "second Surefire execution scoped to the registration package" turned out unnecessary; JUnit 5 and TestNG tests already coexist correctly in one execution. Confirmed by running the full suite (137 tests, both frameworks) with the plugin's default configuration unchanged. |
| T-10 | `ApplicantDtos.PriceGroupRequest` renamed to `SetPriceGroupRequest` | It shared a simple class name with `SetupExtrasService.PriceGroupRequest` (an unrelated record with different fields, `{name, price}`). springdoc-openapi keys schemas by simple name, so the two collided in the generated OpenAPI contract; one silently got the wrong shape in `web/src/generated/api-types.ts`. Found while reviewing the regenerated contract before building the frontend against it, not by a test — there is no automated check for this class of bug yet. |
| T-11 | Applicant photos reuse `LogoImages.process` (crop-to-square PNG, metadata stripped) with `kind = PHOTO` in the shared `image` table | Same pipeline as team logos; no second image-processing class |
| T-12 | Registration rate limiting is a second `FailureRateLimiter` bean (`registrationLimiter`), same pattern as the existing viewer/sign-in limiters | Reuse, not a new mechanism |
| T-13 | `TournamentService.owned`/`ownedForUpdate`/`requireNotArchived` made `public` so the `registration` package can reuse the same ownership checks | Keeps tournament isolation (BR-ACC-02: unauthorized access is 404, never 403) in one place rather than duplicating it |

## 4. Test evidence

`mvnw verify` on 2026-12-13: **137 tests, 0 failures, 0 errors** — 111 JUnit 5 (Module 1, unchanged) + 26 TestNG (Module 2) in one Surefire run, against a real PostgreSQL over real HTTP.

| Test class | Framework | Covers |
|---|---|---|
| `PoolFeasibilityCheckerTest` (7) | TestNG | AC-APP-01/02/04/05/06: pool-full, role-maximum, role-minimum-at-risk, exact violation messages, `eligibleRoles`, `status` |
| `RegistrationIT` (8) | TestNG | AC-REG-01 (helper submission private to the organizer), AC-REG-02 (C-67 payment gate), AC-REG-03/E-02 (double payment confirmation is one row), AC-REG-04 (organizer edit), AC-REG-05/06/07/08 (photo on submission, private until approved then public by viewer code, required-photo setting, photo replace with no orphan image row) |
| `ApprovalIT` (5) | TestNG | AC-APP-02/E-14 (the pool-capacity-exceeded approval is blocked), AC-APP-03 (role-declared enforcement), AC-APP-04/05 (role-minimum feasibility end to end), AC-APP-06 (role-maximum end to end), AC-APP-07 (price-group assignment, locked after the auction starts) |
| `WithdrawalAndRefundIT` (6) | TestNG | AC-WDR-01/02 (withdrawal reopens a place, blocked after the auction starts), AC-FEE-01/02/03/04 (default refund, release refund, organizer override with a required reason, repeated refund request records only one row) |
| `ApiContractIT` (1) | JUnit 5 | The committed `web/src/generated/api-types.ts` matches the live `/v3/api-docs` contract |

Also run against a live jar (real PostgreSQL, real HTTP, no mocks), outside the automated suite:

- An 18-check API smoke test (`e2e/smoke/smoke_module2.py`) through the whole registration → payment → approval → release → refunds → viewer-privacy path, as a fast check that doesn't need a browser.
- A 13-step real-browser demo through the actual React screens (`e2e/journeys/module2_journey.py`), phone-size Chromium, screenshots in [docs/demo/module-2](../demo/module-2/README.md). It found and fixed the schema collision, the tabs overlap, and the missing Setup fields listed above.

## 5. How to review

1. `.\mvnw.cmd -pl app spring-boot:test-run` → <http://localhost:8080>, sign in as `admin` / `change-me-first`, set a password.
2. Create a tournament → **Setup**: try a small squad (e.g. League, 3 teams × 2 players) so the pool fills quickly; set a registration fee and turn on "Require a photo to submit"; save.
3. **Access**: copy the registration link, open it in a private window, submit an application with a photo.
4. **Applicants**: see the pool banner (0 of *N* filled), mark payment verified (approval is blocked before this — C-67), approve in the declared role, watch the banner update.
5. Register a second applicant, verify payment, then **Release** instead of approving: see the refund recorded, visible in the refunds section at the bottom of the page.
6. Open the tournament's viewer link: confirm no applicant name, phone number or payment detail appears anywhere.
7. `.\mvnw.cmd verify` reruns all 137 tests. `api-tests/` (Bruno) has the extended module-2 journey; see its `collection.bru` docs block for the exact run command.

## 6. Known gaps, left open on purpose

- Reopening the schema-collision class of bug: there is no automated check today that would catch two Java DTOs sharing a simple class name and silently colliding in the generated OpenAPI contract. Worth a lint rule or a naming convention if Module 3 adds more request DTOs.
- The refunds ledger shows the raw `reasonCode` (e.g. `RELEASED_UNAPPROVED`) when the organizer didn't type a free-text reason. Understandable, but a human-readable label would read better; left as-is for now (cosmetic).
- Post-auction replacement and withdrawal-after-sale remain explicitly out of scope (P-37), deferred to Module 3.
