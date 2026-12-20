# BoliBazz – Module 2 Low-Level Design: Registration and Payments

Version: 0.1 for owner approval
Date: 2026-12-13
Status: **Design only. No code until you approve this document.**
Builds on: [04 module 1 LLD](04-module-1-ownership-and-setup-lld.md) (reuses `image`, `price_group`, `TournamentAccessGuard`, Problem Details errors, audit log), [05 development plan](05-development-plan.md) (module 2 row).
Covers rules: BR-REG-01 to 08 · BR-APP-01 to 08 · BR-WDR-01, 02 · BR-FEE-01 to 03 · BR-GEN-03 · C-26 to C-30, C-43, C-47, C-62, C-67.
Acceptance criteria satisfied by this module: AC-REG-01 to 08 · AC-APP-01 to 07 · AC-WDR-01, 02 · AC-FEE-01 to 04 · E-02, E-14, E-27, E-45.

---

## 1. Scope

**In module 2**

1. **Public registration form** at the tournament's registration link (module 1 already issues the token): name, phone, declared skills, optional/required photo, submitted by the player or a helper (BR-REG-01, 02, 06, 07).
2. **Cash payment verification**, idempotent by nature (BR-REG-04).
3. **Organizer edit** of any application, whoever submitted it (BR-REG-05), and photo replace/remove (BR-REG-08).
4. **Approval with role choice**, pool-capacity and role-feasibility checks, remaining-places banner (BR-APP-01 to 04).
5. **Price group assignment** at or after approval, until the auction starts (BR-APP-08) — reuses module 1's `price_group` rows.
6. **Rejection** (an invalid/unpaid application closed with no refund) and **release** (a paid-but-unused application closed with a refund) — see §2 for why these are two different outcomes.
7. **Pre-auction withdrawal** of an approved player and the resulting **replacement list** of pending paid applicants (BR-WDR-01).
8. **Refunds ledger**: proposed amount from policy, organizer override with a reason, recorded once (BR-FEE-01 to 03).
9. Module 1's `ProgressContributor` gets a module-2 contribution ("31 of 48 approved").

**Not in module 2** — deferred to module 3, because it needs auction data (teams' purses, sale price) that doesn't exist yet:

| Item | Why it waits | Built in |
|------|--------------|----------|
| Withdrawing a **sold** player (BR-WDR-02 already blocks this pre-module-3: there's nothing to withdraw from before a sale exists) | No sale record yet | Module 3 |
| Post-auction replacement assigned directly to a team at base price, with purse history showing refunded + charged (BR-WDR-03, 04) | Needs team purses and the sold player's price | Module 3 |
| Short-handed lineups and walkovers (BR-WDR-05 to 07) | Needs fixtures and lineups | Module 4 |
| The auction itself; it only reads approved players, their roles and price groups | Module 3 |

This is a **sequencing choice, not a rule change** — BR-WDR-03 to 07 are unchanged, just implemented when module 3 exists. Flagged as **P-37** below.

## 2. Two decisions I'm making for this design (technical/interpretive, listed for your review — not blocking)

| # | Decision | Why |
|---|---------|-----|
| **P-35** | **Rejected and Released are two different terminal states.** Rejected = the organizer closes an application that never had a verified payment (duplicate, ineligible, fake) — no refund, because nothing was collected. Released = a **paid** applicant the organizer decides not to use — closed with a refund proposal (BR-FEE-01). Both keep BR-REG-07's wording ("pending, rejected or released") distinct, and both are excluded from the approved-pool count. | BR-REG-07 already uses both words for different things; the workflow diagram in 03-workflows.md only drew "Released", so I'm making this explicit. |
| **P-36** | **Payment-verify, release and withdraw are idempotent by domain state, not by an `Idempotency-Key` header.** A second "mark paid" call sees the applicant is already `PAYMENT_VERIFIED` and returns 200 unchanged with "Already recorded" (BR-REG-04, E-02) instead of creating a fee record twice. Same pattern for release/refund (BR-FEE-03) and withdraw. Module 1 used `Idempotency-Key` for *creates* where a retried POST could otherwise create two rows with different IDs; these module-2 actions transition one already-identified row, so the existing status is itself the de-duplication check — one less header to send from the UI. | Simpler than carrying idempotency keys through retry logic, for actions where the row's own state already prevents a double effect. |
| **P-37** | Post-auction replacement and withdrawal-after-sale (BR-WDR-02 to 07) are implemented in module 3, not module 2 (see §1 table). | No sale/purse data exists until module 3. |
| **P-38** | **TestNG for module 2's new tests only** (your answer today); module 1's 111 JUnit 5 tests are untouched. See §9 for how both run in one `mvnw verify`. | Your instruction. |

## 3. Data model (Flyway V006)

```mermaid
erDiagram
  TOURNAMENT ||--o{ APPLICANT : registers
  APPLICANT |o--o| IMAGE : photo
  APPLICANT |o--o| PRICE_GROUP : assigned_to
  APPLICANT ||--o{ REFUND : has
  APP_USER ||--o{ REFUND : records
```

### 3.1 `applicant`

One row per application, carried through its whole lifecycle (submit → paid → approved → withdrawn, or submit → paid → released, or submit → rejected). Splitting "applicant" from "player" into two tables would just mean copying the same columns across at approval time for no benefit, so there's one table.

| Column | Type | Notes |
|-------|------|------|
| id | uuid PK | |
| tournament_id | uuid FK → tournament | BR-ACC-02 isolation |
| name | text | 2–60 chars |
| phone | text | 6–15 digits; **private**, never in a viewer or public response |
| declared_batting, declared_bowling | boolean | At least one true (checked by `RulesValidator`-style pure function, not a DB constraint, so the message can be specific) |
| submitted_by | `SELF` / `HELPER` | BR-REG-01 |
| photo_image_id | uuid null | → `image` (kind `PHOTO`); composite FK to the same tournament, same pattern as `team.logo_image_id` |
| status | `SUBMITTED` / `PAYMENT_VERIFIED` / `APPROVED` / `REJECTED` / `RELEASED` / `WITHDRAWN` | P-35 |
| payment_verified_at, payment_verified_by | timestamptz null, uuid null | |
| approved_role | `BATSMAN` / `BOWLER` / `ALL_ROUNDER` null | Set only at approval (BR-APP-01) |
| approved_at, approved_by | timestamptz null, uuid null | |
| price_group_id | uuid null | → `price_group`; same tournament (composite FK) |
| closed_at, closed_by, closed_reason | timestamptz null, uuid null, text null | Filled for REJECTED / RELEASED / WITHDRAWN (one pair of columns, not three, since only one close can ever happen) |
| created_at, updated_at, version | | |

Indexes: `(tournament_id, status)` for the approval/pool queries; `(tournament_id, lower(name))` is **not** unique — two different players can share a name (brief gives no rule against it).

### 3.2 `refund`

| Column | Type | Notes |
|-------|------|------|
| id | uuid PK | |
| tournament_id | uuid FK | |
| applicant_id | uuid FK → applicant (same tournament) | |
| reason_code | `WITHDRAWAL_BEFORE_AUCTION` / `RELEASED_UNAPPROVED` / `ORGANIZER_OVERRIDE` | Drives the default-amount proposal (BR-FEE-01); `ORGANIZER_OVERRIDE` always carries a free-text reason |
| proposed_amount, recorded_amount | int, int | `proposed` = what the policy suggests; `recorded` = what the organizer actually confirmed (can differ, BR-FEE-02) |
| reason_text | text null | Required when `reason_code = ORGANIZER_OVERRIDE` |
| recorded_by, recorded_at | uuid, timestamptz | |

One refund row per applicant close event; the unique constraint `(applicant_id)` — an applicant can only be closed once (P-35), so this also prevents a second refund for the same applicant (BR-FEE-03, E-?? duplicate refund tap is additionally caught by P-36 at the API level before a row is even attempted).

### 3.3 Reused from module 1

`image` (kind `PHOTO`, already in V004), `price_group` (already in V004), `tournament_rules.registration_fee_inr` / `refund_before_auction` / `refund_after_auction_start` / `refund_released_unapproved` / `photo_required` (already in V002/V003), `tournament.registration_token` (already in V002), `tournament.auction_started_at` (set by module 3; module 2 only reads it to block withdrawal once true), `tournament.first_payment_verified_at` (set by this module, drives the C-62 fee lock module 1 already enforces).

## 4. The pool-feasibility checker

`PoolFeasibilityChecker` — a pure Java class, no Spring or database code, same pattern as module 1's `RulesValidator`/`ImpactCalculator` (§5 of document 04). It takes the tournament's role limits (from `tournament_rules`, already loaded) and the current approved counts by role, and answers two questions:

- `canApprove(role, currentCounts, limits, requiredPool)` → BR-APP-02 (pool already full) and BR-APP-03 (role max exceeded, or too few places left to reach another role's minimum), with the exact message and, for a dual-skill applicant, which of their eligible roles would work (AC-APP-04/05).
- `remainingPlaces(currentCounts, limits)` → feeds the pool banner (BR-APP-04) shown on every approval screen and in `GET /pool` (§6.4).

Both the approve endpoint and the pool-banner endpoint call the same class, so the banner's numbers and the approve decision can never disagree — same reasoning as module 1's preview/save pair.

This class is written once here and **module 3 reuses it unchanged** at auction start for the full feasibility recheck (BR-APP-05) and before every bid (brief §5) — it only needs live counts, which module 3 already has to track.

## 5. Public registration endpoints (no sign-in, rate-limited)

| Method and path | Body → result | Notes |
|---|---|---|
| `GET /register/{token}` | → `{tournamentName, registrationFeeInr, photoRequired}` | 404 for an unknown or regenerated token. Only public-safe fields — no counts, no team names. |
| `POST /register/{token}` (multipart) | `{name, phone, declaredBatting, declaredBowling, submittedBy}` + optional `photo` → 201 `{applicantId}` | "Submitted – pay the organizer ₹{fee} in cash" (BR-REG-01). `declaredBatting`/`declaredBowling`: at least one true → 422 `NO_SKILL_DECLARED`. Photo: required/optional per `photoRequired`; JPEG/PNG/WebP ≤ 5 MB, centre-cropped (reuses module 1's image pipeline). Rate-limited per address (same approach as module 1's viewer-code lookup, T-5) so one phone can't flood submissions. |

No idempotency key here: a resubmission is just a second application (the organizer merges/rejects duplicates by hand — brief doesn't define auto-merge, and guessing at one would be scope nobody asked for).

## 6. Organizer endpoints (`/api/v1/tournaments/{tid}/applicants`, signed in, tournament-scoped)

### 6.1 List and edit

| Method and path | Result |
|---|---|
| `GET ?status=SUBMITTED,PAYMENT_VERIFIED,...` | List: name, declared skills, status, submitted date. **Phone is included here** (organizer-only view) but never in any viewer/public response (E-27, BR-ACC-02 pattern). |
| `GET /{id}` | Full detail including photo URL and refund history |
| `PATCH /{id}` `{name?, phone?, declaredBatting?, declaredBowling?}` | Edit at any stage, any submitter (BR-REG-05); audited (BR-GEN-03) |
| `PUT /{id}/photo` (multipart) · `DELETE /{id}/photo` | Replace/remove (BR-REG-08), audited |

### 6.2 Payment and approval

| Method and path | Result |
|---|---|
| `POST /{id}/verify-payment` | `SUBMITTED → PAYMENT_VERIFIED`, sets `tournament.first_payment_verified_at` if unset (C-62). Already verified → 200 unchanged, `{alreadyRecorded: true}` (P-36, AC-REG-03, E-02). |
| `POST /{id}/approve` `{role, priceGroupId?}` | `PAYMENT_VERIFIED → APPROVED`. Not yet paid → 422 `PAYMENT_NOT_VERIFIED` "Verify payment first." (C-67, AC-REG-02). Role not offered by declared skills → 422 `ROLE_NOT_DECLARED`. Blocked by `PoolFeasibilityChecker` → 422 `POOL_INFEASIBLE` with the reason and, if any, a suggested role (AC-APP-04..06). |
| `PATCH /{id}/price-group` `{priceGroupId}` (null clears it) | Only `APPROVED`, only before `auction_started_at` (BR-APP-08) → else 422 `FIELD_LOCKED`, same pattern as module 1's lock errors |

### 6.3 Closing an application

| Method and path | Result |
|---|---|
| `POST /{id}/reject` `{reason}` | Only from `SUBMITTED` (never paid) → `REJECTED`, no refund row (P-35) |
| `POST /{id}/release` `{refundAmount?, reason?}` | Only from `PAYMENT_VERIFIED` (paid, never approved) → `RELEASED` + a `refund` row. `refundAmount` omitted → policy default (`refund_released_unapproved`, BR-FEE-01); supplied → BR-FEE-02 override, `reason` then required. Already closed → 200 unchanged (P-36, AC-FEE-04). |
| `POST /{id}/withdraw` `{refundAmount?, reason}` | Only from `APPROVED`, only while `auction_started_at IS NULL` → `WITHDRAWN` + a `refund` row (default from `refund_before_auction`, usually full, BR-FEE-01). After the auction started → 422 `WITHDRAW_AFTER_AUCTION_START` "Withdrawals after the auction start happen in the auction screens" (BR-WDR-02; the module-3 flow for a *sold* player is the one in that message). Already withdrawn → 200 unchanged. |

### 6.4 Pool and replacement list

| Method and path | Result |
|---|---|
| `GET /pool` | `{requiredPool, approvedCount, byRole: {BATSMAN: {approved, min, max}, BOWLER: {...}, ALL_ROUNDER: {...}}, remainingPlaces}` (BR-APP-04) — same numbers module 1's progress screen and the approval screen both show |
| `GET /replacement-list` | `PAYMENT_VERIFIED` applicants not yet approved, with which roles each could fill given current pool state — "At 48 of 48, remaining paid applicants form the replacement list" (workflow step 6) |
| `GET /refunds` | Ledger: applicant, reason, proposed vs. recorded amount, recorded by/at — private to the organizer |

All write endpoints: `If-Match: <version>` → stale version returns `409 STALE_VERSION`, same convention as module 1.

**Testing without the UI (C-54):** every endpoint above is in the Bruno collection and Swagger, same as module 1.

## 7. Validation rules

| ID | Rule | Example message | Source |
|----|------|-----------------|--------|
| V2-01 | At least one of `declaredBatting`/`declaredBowling` true | "Declare batting, bowling, or both." | BR-REG-02 |
| V2-02 | Photo required when `photoRequired` is set | "Add a photo to submit your application." | BR-REG-06 |
| V2-03 | `approve.role` ∈ roles allowed by declared skills (batting-only → Batsman only; both → any of the three) | "Rahul only declared batting; approve him as Batsman." | BR-APP-01, AC-APP-03 |
| V2-04 | Pool/role feasibility (via `PoolFeasibilityChecker`) | "The last 2 places must be All-rounders (6 needed, 4 approved)." | BR-APP-03, AC-APP-04/06 |
| V2-05 | `release`/`withdraw` reason required when `refundAmount` differs from the policy default | "Give a reason for a different refund amount." | BR-FEE-02 |
| V2-06 | `withdraw` blocked once `auction_started_at` is set | see §6.3 | BR-WDR-02 |
| V2-07 | `price-group` change blocked once `auction_started_at` is set | "Locked because the auction started." | BR-APP-08, BR-SET-11b |

## 8. Privacy (BR-ACC-02 pattern, E-27, E-45)

- Phone, pending/rejected/released applications, refunds, and the registration fee amount collected are **never** returned by any endpoint reachable with just a viewer code.
- A photo is served from `/applicants/{id}/photo` (organizer, always) and from a **separate** viewer-facing path that 404s until `status = APPROVED` (E-45) — reuses module 1's `image` ETag/cache-control pattern.
- Module 6 (viewer portal) will read approved players' name/photo/role only; it has nothing to build yet in module 2 beyond that one photo path existing and being gated correctly, which this module's own tests cover (§9).

## 9. Screens (mobile-first, reuses module 1's form/validation components)

| # | Screen | Key behaviour | Empty/error states |
|---|-------|---------------|---------------------|
| S11 | Public registration form | Name, phone, skill checkboxes, camera/gallery photo with crop preview, submit button disabled until valid | "Add a photo to submit" when required; "This registration link isn't active" for a bad/regenerated token |
| S12 | Submitted confirmation | "Submitted — pay the organizer ₹300 in cash" | — |
| S13 | Applicants list | Status tabs (Submitted · Paid · Approved · Replacement list · Released · Rejected · Withdrawn), search by name, quick actions per row | "No applications yet. Share the registration link." |
| S14 | Approval screen | Declared skills, role picker (only eligible roles enabled), price group picker, sticky pool banner ("31 of 48 · Bat 14/24 · Bowl 12/24 · AR 5/18"), blocked reason + suggested role inline | Pool full: "Pool is full. This application stays on the replacement list." |
| S15 | Edit applicant | Name/phone/skills, photo replace/remove | — |
| S16 | Reject / Release / Withdraw dialogs | Reason field, refund amount pre-filled from policy and editable (release/withdraw only) | "Give a reason for a different amount" |
| S17 | Refunds ledger | Table: applicant, reason, proposed vs. recorded, by/at | "No refunds recorded yet." |

Accessibility: same WCAG 2.1 AA bar as module 1 (44×44 px targets, focus-to-error, no colour-only signal).

## 10. Project structure additions

```
app/src/main/java/com/bolibazz/
  registration/   applicant (entity/service/controller), photo (reuses image service),
                  PoolFeasibilityChecker, refund, pool/replacement-list queries
  └── (package sits next to tournament/ and identity/ from module 1)
src/main/resources/db/migration/V006__applicants_and_refunds.sql
web/src/features/registration/   public form (unauthenticated route) + organizer screens S13-S17
```

## 11. Tests (TestNG for new module-2 tests, P-38)

Module 1's 111 tests stay on JUnit 5 / Spring's test slices, untouched. Module 2's new unit and API tests are written in **TestNG** (`@Test`, `@DataProvider` for table-driven cases, `@BeforeMethod`). Both run from one `mvnw verify`:

- Add `org.testng:testng` (test scope) alongside the existing `spring-boot-starter-test`.
- Surefire runs two executions: the default execution keeps running JUnit 5 classes (`**/*Test.java`, `**/*IT.java` under `tournament/`, `identity/`, `shared/` — module 1's existing packages); a second execution is configured with `<provider>org.apache.maven.surefire.testng.TestNgProvider</provider>` and `<includes>com/bolibazz/registration/**/*Test.java</includes>`, so module 2's package is TestNG's territory and module 1's packages are JUnit's. No class is picked up by both.
- `spring-boot-starter-test` still supplies Spring's test context support; TestNG tests that need a running Spring context use `AbstractTestNGSpringContextTests` (Spring's own TestNG integration, not a new dependency) instead of `@SpringBootTest` + JUnit.

| Level | What | Examples |
|------|------|---------|
| Unit (TestNG) | `PoolFeasibilityChecker` table-driven via `@DataProvider` | AC-APP-04/05/06 exact messages; role-suggestion logic for dual-skill applicants |
| Integration (TestNG + Spring, embedded PostgreSQL) | Full lifecycle, locks, isolation, idempotent actions | AC-REG-03 (double payment-confirm), AC-FEE-04 (double refund), C-62 fee lock after first payment, organizer-B 404 on applicant IDs from tournament A |
| API (MockMvc + Bruno) | Every endpoint over HTTP | Each AC-REG/APP/WDR/FEE has an API test; Bruno collection extended with the registration/approval/withdraw/refund journey |
| Security/privacy | E-27, E-45 | Viewer-reachable paths never return phone, pending applications, refunds, fee amounts, or an unapproved player's photo |
| Frontend (Vitest) | Form validation, pool banner | — |
| End-to-end (Playwright) | Whole journey | Helper submits Rahul with a photo → organizer confirms payment → approves as Batsman → assigns Gold price group → withdraws him before the auction with a full refund → replacement list shows the remaining paid applicants |

**Module 2 is done when:** every test above passes in CI, the security/privacy checklist is reviewed, and you've accepted a demo of the end-to-end journey (same bar as module 1, document 06 §4-6).

## 12. Decisions applied in this design

| ID | Decision | Where in this design |
|----|---------|---------------------|
| C-26 to C-30 | Approval feasibility, withdrawal, replacement, refunds | §4, §6.2, §6.3 |
| C-43 | Price group at/after approval, until auction start | §6.2 |
| C-47 | Photo privacy before/after approval | §8 |
| C-62 | Fee locks at first verified payment | §3.3, §6.2 |
| C-67 | Payment verified before approval (was A-02) | §6.2, V2 table |
| P-35 to P-38 | Rejected vs. released, domain-state idempotency, module-3 deferral, TestNG scope | §2, §9 |

## 13. Still open, not blocking module 2

- Module 3: O-12 is irrelevant here; feasibility recheck at auction start reuses `PoolFeasibilityChecker` (§4).
- Module 4/5: O-12 to O-15, R-01 — unaffected by this module.
- No new open decisions were raised by this design.
