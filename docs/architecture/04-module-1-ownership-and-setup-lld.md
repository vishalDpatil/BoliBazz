# BoliBazz – Module 1 Low-Level Design: Ownership and Setup

Version: 0.2 for owner approval (updated with decisions C-52 to C-64)
Date: 2026-12-13
Status: **Design only. Stack decisions C-52 to C-58 and module decisions C-59 to C-64 are confirmed. No code until you approve this document as a whole.**
Builds on: [02 technical architecture](02-technical-architecture-and-cost.md), [03 readiness review](03-implementation-readiness-review.md), C-51 (invite-only organizers), C-54 (REST API testable on its own), C-59 to C-64.
Covers rules: BR-ACC-01, 02, 03 (login part), 04 (link creation), 06 · BR-SET-01 to 11c · C-10, C-12, C-15, C-21 to C-23 (counts only), C-30 (settings), C-31, C-38, C-39, C-51.
Acceptance criteria satisfied by this module: AC-SET-01 to 05, AC-ACC-05, AC-ACC-10 (plus the setup half of AC-ACC-01/02).

---

## 1. Scope

**In module 1**

1. **Platform admin:** creates, resets and disables organizer accounts (C-51).
2. **Sign-in:** sign-in, sign-out, forced password change at first login, lock-out after failed attempts.
3. **Tournaments:** create, rename, list, switch between, archive, delete (organizer: before any registration; platform admin: any time, after an automatic export, C-64), copy settings from an earlier tournament, and **named settings templates** (C-59).
4. **All tournament settings (BR-SET-01 to 08)** with an **instant impact preview** and plain-language validation.
5. **Teams:** names, short codes, logos. **Price groups.**
6. **Lock rules:** settings lock at the auction start, at the first Official league result and at the other lock points in §6, each with its reason shown.
7. **Access credentials:**
   - Viewer code: generate and regenerate.
   - Registration link token: created here; the form itself is built in module 2.
   - Scorer login: create, reset and disable, with scorer sign-in working. Scoring screens come in module 5.
8. **Tournament progress:** a checklist with the "next valid step".
9. **Shared foundations** used by every later module: error format, audit log, idempotency keys, tournament access guard, Flyway setup, CI, Docker Compose.

**Not in module 1**

| Item | Built in |
|------|----------|
| Registration form, payments, approvals | Module 2 |
| The auction itself; it only reads the settings | Module 3 |
| Fixture rows and the knockout draw (module 1 shows only match counts) | Module 4 |
| Viewer pages (module 1 has only a check that a viewer code is valid) | Module 6 |

## 2. Users and sign-in (C-51)

| Account type | Created by | Signs in with | Password reset by |
|--------------|-----------|---------------|-------------------|
| Platform admin | First start of the app, from server settings (`BOLIBAZZ_ADMIN_USERNAME`, `BOLIBAZZ_ADMIN_INITIAL_PASSWORD`); must change password at first login | Username + password | Server operator, by command-line reset |
| Organizer | Platform admin | Username + password | Platform admin (new one-time temporary password) |
| Scorer | The tournament's organizer; one per tournament | Username + password | That organizer (C-39) |
| Viewer | – | Viewer code only (no account) | Organizer regenerates the code |

The platform admin is also an organizer, so you can run your own tournaments from the same login. The platform admin can also see every organizer's tournament list (names, stage and owner only, no private data) and permanently delete a tournament under C-64.

**Flows**

- **First login:** the user signs in with the temporary password and is taken straight to "Set your password". Every other API call returns `403 PASSWORD_CHANGE_REQUIRED` until they've changed it.
- **Forgotten password:** the organizer contacts you on WhatsApp. You press "Reset password" and get a new temporary password, shown once with **Copy** and **Share on WhatsApp** buttons. All of that organizer's open sessions end immediately.
- **Lock-out:** 5 wrong passwords lock that username for 15 minutes ("Too many attempts. Try again at 19:42."). Per-IP rate limit: 20 sign-in attempts per minute.

**Password policy:** at least 10 characters, no forced symbols, and checked against a built-in list of common passwords. Passwords are hashed with **bcrypt** (Spring Security's default encoder). Document 02 named Argon2id; bcrypt avoids an extra library and is sized for the 1-OCPU server. This is a technical change, not a business one.

**Sessions:** server-side sessions stored in PostgreSQL (Spring Session JDBC). The cookie is `SESSION`, `HttpOnly`, `Secure`, `SameSite=Lax`, with a 12-hour inactivity timeout so a full match day doesn't sign anyone out. CSRF protection uses a cookie-to-header token, `XSRF-TOKEN` → `X-XSRF-TOKEN`. Each account has a `credential_version`; any reset, disable or password change increments it and deletes that account's sessions. That's how AC-ACC-10 works: the old scorer session's next action is refused.

## 3. Data model (Flyway V001–V003)

```mermaid
erDiagram
  APP_USER ||--o{ TOURNAMENT : owns
  TOURNAMENT ||--|| TOURNAMENT_RULES : has
  TOURNAMENT ||--|{ TEAM : has
  TOURNAMENT ||--o{ PRICE_GROUP : has
  TOURNAMENT ||--o| SCORER_LOGIN : has
  TOURNAMENT ||--o{ IMAGE : stores
  TEAM |o--o| IMAGE : logo
  TOURNAMENT ||--o{ AUDIT_LOG : records
  APP_USER ||--o{ AUDIT_LOG : acts
```

All IDs are UUIDs (version 7, time-ordered), so they can't be guessed or counted. Times are stored as `timestamptz` in UTC and shown in IST. Rupees and virtual points are whole numbers (A-01).

### 3.1 `app_user`
| Column | Type | Notes |
|-------|------|------|
| id | uuid PK | |
| username | text, unique on `lower(username)` | 3–30 chars, `a–z 0–9 . _ -` |
| display_name | text | |
| phone | text null | Private; admin-only |
| password_hash | text | bcrypt |
| is_platform_admin | boolean | |
| must_change_password | boolean | |
| status | `ACTIVE` / `DISABLED` | |
| failed_attempts, locked_until | int, timestamptz | Lock-out |
| credential_version | int | Bumped on reset, disable or password change |
| created_at, updated_at, version | | `version` = optimistic lock |

### 3.2 `tournament`
| Column | Type | Notes |
|-------|------|------|
| id | uuid PK | |
| owner_id | uuid FK → app_user | BR-ACC-01 |
| name | text | 3–60 chars, unique per owner among non-deleted tournaments (case-insensitive) |
| status | `ACTIVE` / `ARCHIVED` | |
| viewer_code | char(8), globally unique | Alphabet without 0/O/1/I/L |
| viewer_code_version | int | |
| registration_token | text(22), globally unique | Random, URL-safe; used by module 2 |
| auction_started_at | timestamptz null | Set by module 3; drives the C-31/C-38 locks |
| first_toss_at | timestamptz null | Set by module 5; drives C-61 |
| first_payment_verified_at | timestamptz null | Set by module 2; drives C-62 |
| first_official_league_result_at | timestamptz null | Set by module 5; drives the C-10/C-12 locks |
| first_official_result_at | timestamptz null | Set by module 5; drives the MVP-formula lock (P-19) |
| copied_from_id | uuid null | Audit only |
| created_at, updated_at, version | | |

The lock timestamps are **set once, never cleared**, by later modules through one service method (`TournamentMilestones.mark(...)`). Module 1 only reads them.

### 3.3 `tournament_rules` (one row per tournament)
Typed columns rather than one JSON blob, so the database itself enforces ranges.

| Group | Columns (default for a new tournament) |
|-------|---------------------------------------|
| Format | `format` LEAGUE / KNOCKOUT / LEAGUE_PLAYOFFS (LEAGUE_PLAYOFFS) |
| Teams and squads | `team_count` (6), `squad_size` (8), `playing_side` (8) |
| Role limits | `bat_min` 2, `bat_max` 4, `bowl_min` 2, `bowl_max` 4, `ar_min` 1, `ar_max` 3 |
| Auction | `purse` (10,000), `base_price` (500), `min_increment` (50) |
| Top-ups | `topup_fee_inr` (0), `topup_points` (0), `topup_max` (0 = off) |
| Match | `overs_per_side` (5), `bowling_pattern_type` FRESH_EVERY_OVER / CUSTOM, `bowling_pattern` int[] (e.g. {2,1,1}), `last_batter_plays_alone` (false), `solo_run_counting` ALL / PAIRS_ONLY (ALL), `free_hit` (true), `tie_policy` LEAGUE_POINT_KNOCKOUT_SUPER_OVER / SUPER_OVER_ALWAYS (first) |
| League | `points_win` 2, `points_tie` 1, `points_no_result` 1, `points_loss` 0, `tie_breakers` text[] (POINTS, WINS, NRR, HEAD_TO_HEAD, DRAW), `round_robin` SINGLE / DOUBLE (SINGLE), `playoff_format` TOP4 / IPL / TOP2 (TOP4) |
| Registration | `registration_fee_inr` (0), `refund_before_auction` FULL, `refund_after_auction_start` NONE, `refund_released_unapproved` FULL (C-30), `photo_required` (false, P-17) |
| Stats | `mvp_points_run` 1, `mvp_points_wicket` 12, `mvp_points_dot` 1 (P-19), `outlook_threshold_pct` 50 (C-49) |
| Concurrency | `version` |

The defaults match the example tournament used in the acceptance criteria (purse 10,000, base 500, increment 50, roles 2–4 / 2–4 / 1–3, 5 overs). The registration fee defaults to ₹0 and the organizer enters it (₹300 in the acceptance-criteria example).

### 3.4 Other tables
- **`team`:** `id`, `tournament_id`, `position` (1..n), `name` (1–30 chars, unique per tournament, case-insensitive), `short_code` (2–4 capitals, unique per tournament), `logo_image_id` null, `version`.
- **`settings_template`** (C-59): `id`, `owner_id` → app_user, `name` (unique per owner, case-insensitive), `rules` jsonb (a full snapshot of `tournament_rules` minus IDs, with a `schema_version` so old templates still load after later migrations), `price_groups` jsonb, `teams` jsonb null (names, short codes and logo bytes as base64, only if "include teams" was ticked), `created_at`, `updated_at`, `version`. Owned by the organizer, not by a tournament, so it survives tournament deletion. Never contains players, payments, credentials or scores.
- **`price_group`:** `id`, `tournament_id`, `name` (unique per tournament), `price` (> 0), `version`.
- **`image`:** `id`, `tournament_id`, `kind` LOGO / PHOTO, `content` bytea, `mime`, `width`, `height`, `sha256`, `created_at`. Shared with module 2 photos.
- **`scorer_login`:** `id`, `tournament_id` (unique), `username` (globally unique), `password_hash`, `must_change_password`, `status`, `credential_version`, `failed_attempts`, `locked_until`.
- **`audit_log`:** `id`, `tournament_id` null, `actor_type` ADMIN / ORGANIZER / SCORER / SYSTEM, `actor_id`, `action` (e.g. `RULES_UPDATED`), `entity`, `entity_id`, `before` jsonb, `after` jsonb, `at`. **Append-only:** the app's database user has no UPDATE or DELETE rights on this table.
- **`tournament_tombstone`** (C-64): `tournament_id`, `name`, `owner_id`, `deleted_by`, `deleted_at`, `reason`, `export_file`, `backup_file`. Kept forever; holds no player or payment data.
- **`idempotency_key`:** `tournament_id` null, `actor_id`, `key`, `request_hash`, `response_status`, `response_body`, `created_at`; unique (`actor_id`, `key`); purged after 7 days.
- **Spring Session tables:** `spring_session`, `spring_session_attributes`.

### 3.5 Tournament isolation (BR-ACC-02)
- Every tournament-owned table has `tournament_id NOT NULL`. Composite foreign keys, for example `team.logo_image_id` → (`image.id`, `image.tournament_id`), make it impossible to attach Kings' logo from Diwali Cup to a Sunday League team.
- Repository methods always take the tournament ID, e.g. `findByIdAndTournamentId`. There's no bare `findById` on tournament-owned data; an ArchUnit test enforces this.
- `TournamentAccessGuard` resolves `{tid}` from the URL and checks that the signed-in organizer owns it. A tournament ID or child ID that belongs to someone else returns **404, not 403**, so its existence isn't revealed.

## 4. API contract (REST, JSON, `/api/v1`)

**Conventions**
- Every write sends `X-XSRF-TOKEN`.
- `POST` writes that create something also send an `Idempotency-Key` (UUID). A repeat with the same key returns the first response.
- Updates send `If-Match: <version>`. A stale version returns `409 STALE_VERSION` with the current data.
- Errors use **RFC 9457 Problem Details**: `{ type, title, status, code, detail, violations: [{ field, code, message, params }] }`. `message` is the plain-English text shown on screen.

### 4.1 Auth
| Method and path | Body → result | Notes |
|---|---|---|
| `POST /auth/login` | `{username, password}` → `{user, mustChangePassword}` | 401 `BAD_CREDENTIALS` (same message for an unknown user or a wrong password); 423 `LOCKED_OUT` with `retryAt` |
| `POST /auth/logout` | – → 204 | |
| `GET /auth/me` | → `{id, username, displayName, roles, mustChangePassword}` | Also issues the CSRF cookie |
| `POST /auth/change-password` | `{currentPassword, newPassword}` → 204 | Ends the user's other sessions |
| `POST /auth/scorer/login` | `{username, password}` → `{tournamentId, tournamentName}` | Scorer session scoped to one tournament |

### 4.2 Platform admin (`is_platform_admin` only)
| Method and path | Result |
|---|---|
| `GET /admin/organizers` | List with status, number of tournaments, last sign-in |
| `POST /admin/organizers` `{username, displayName, phone?}` | 201 `{id, temporaryPassword}` (shown once) |
| `POST /admin/organizers/{id}/reset-password` | `{temporaryPassword}`; ends their sessions |
| `POST /admin/organizers/{id}/disable` · `/enable` | 204; disabling ends their sessions |
| `GET /admin/tournaments?ownerId=` | All tournaments: name, owner, stage, created date (no private data) |
| `POST /admin/tournaments/{tid}/delete` `{confirmName, reason}` | C-64. 422 if `confirmName` doesn't match. Runs in order: (1) create the export file and a full `pg_dump`; stop if either fails; (2) delete all the tournament's data in one transaction; (3) write the tombstone; (4) close any open viewer and scorer sessions. Returns `{exportFile, backupFile}`. |

### 4.3 Tournaments
| Method and path | Result |
|---|---|
| `GET /tournaments?status=ACTIVE` | My tournaments: `{id, name, status, stage, nextStep}` |
| `POST /tournaments` `{name, source: {type: DEFAULTS \| TOURNAMENT \| TEMPLATE, id?}, includeTeams?}` | 201 tournament from defaults, a copy of an earlier tournament, or a template (C-59) |
| `GET /tournaments/{tid}` | Details and milestones |
| `PATCH /tournaments/{tid}` `{name}` | Rename |
| `POST /tournaments/{tid}/archive` · `/unarchive` | Archived tournaments are read-only |
| `DELETE /tournaments/{tid}` | Organizer: only while no registration exists; otherwise 422 `DELETE_NOT_ALLOWED` "Players have registered. Archive it instead." (C-64) |
| `GET /tournaments/{tid}/progress` | Checklist and `nextStep` (§7) |

### 4.3a Settings templates (C-59)
| Method and path | Result |
|---|---|
| `GET /templates` | My templates: name, summary (e.g. "6 × 8 · 5 overs · purse 10,000"), updated date |
| `POST /tournaments/{tid}/save-as-template` `{name, includeTeams}` | 201 template (snapshot of the current settings) |
| `GET /templates/{id}` · `PATCH /templates/{id}` `{name}` · `DELETE /templates/{id}` | View, rename, delete. Deleting a template never affects tournaments created from it. |

A template saved under older limits or an older rule format is revalidated when used; any problem is shown in the normal setup screen, so it can't create an invalid tournament.

### 4.4 Settings
| Method and path | Result |
|---|---|
| `GET /tournaments/{tid}/rules` | `{rules, version, locks: {field: {locked, reason}}, impact}` |
| `POST /tournaments/{tid}/rules/preview` | Draft rules → `{impact, violations, warnings, changes}`. **Saves nothing.** Called about 300 ms after the user stops typing. |
| `PUT /tournaments/{tid}/rules` | Full replacement → 200, or 422 `RULES_INVALID` / `FIELD_LOCKED`, or 409 `STALE_VERSION` |

`changes` lists each derived value that differs from the saved settings, e.g. `{"requiredPool": [48, 64], "leagueMatches": [15, 28]}`. The screen shows these as "48 → 64".

### 4.5 Teams, logos, price groups
| Method and path | Result |
|---|---|
| `GET /tournaments/{tid}/teams` | Teams in order |
| `PATCH /tournaments/{tid}/teams/{teamId}` `{name, shortCode}` | Rename (allowed at any time, audited) |
| `PUT /tournaments/{tid}/teams/{teamId}/logo` (multipart) | Up to 5 MB, JPEG/PNG/WebP (checked from the file contents), centre-cropped and re-encoded to 256 × 256 WebP, metadata removed |
| `DELETE /tournaments/{tid}/teams/{teamId}/logo` | Team shows its short code instead |
| `GET /tournaments/{tid}/teams/{teamId}/logo` | Image with `ETag` and `Cache-Control: max-age=86400` |
| `GET` / `POST /tournaments/{tid}/price-groups` · `PATCH` / `DELETE …/{groupId}` | Locked once the auction starts (C-38). From module 2 on, delete is blocked if players are assigned to the group. |

### 4.6 Access credentials
| Method and path | Result |
|---|---|
| `GET /tournaments/{tid}/access` | `{viewerCode, registrationUrl, scorer: {username, status} or null}` |
| `POST …/access/viewer-code/regenerate` | New code; the old one stops working at once (AC-ACC-05) |
| `POST …/access/scorer` `{username?}` | Creates the scorer login (suggested username e.g. `diwalicup-scorer`) → `{username, temporaryPassword}` |
| `POST …/access/scorer/reset-password` · `/disable` · `/enable` | Ends scorer sessions (AC-ACC-10) |
| `POST /viewer/resolve` `{code}` | Public, rate-limited → `{tournamentId, tournamentName}` or 404. Module 6 builds the viewer pages on top of this. |

The API types are generated from the Spring controllers (springdoc OpenAPI) into TypeScript (`openapi-typescript`). CI fails if the committed types are out of date, so the frontend and backend can't drift apart.

**Testing the API without the UI (C-54):** Swagger UI at `/swagger-ui` and the OpenAPI document at `/v3/api-docs` are on locally and in staging, and in production only for a signed-in platform admin. A **Bruno** collection (plain-text files, free, kept in the repository under `api-tests/`) covers every endpoint with ready-made requests, including sign-in and the CSRF header. The API enforces exactly the same rules as the screens: a request that the UI would block is blocked by the API with the same message.

## 5. Validation rules and impact preview

Validation and the impact numbers live in two **pure Java classes** with no Spring or database code: `RulesValidator` and `ImpactCalculator`. Both the preview endpoint and the save endpoint use them, so what you see in the preview is exactly what saving enforces.

### 5.1 Blocking rules (save refused, message shown)
| ID | Rule | Example message | Source |
|----|------|-----------------|--------|
| V-01 | Team count within platform bounds (C-63: 2–32), and at least: 2 for knockout, 3 for league, 3 for a Top-2 playoff, 4 for Top-4 or IPL playoffs | "Top-4 semi-finals need at least 4 teams; you have 3." | BR-FIX-03, C-15 |
| V-02 | Squad size 2–25 (C-63); playing side between 2 and squad size; overs per side 1–50 | "Playing side can't be more than the squad size of 8." | BR-SET-02, BR-SET-06 |
| V-03 | Each role: 0 ≤ min ≤ max; sum of minimums ≤ squad size ≤ sum of maximums | "Role maximums add up to 6, less than the squad size of 8." | BR-SET-03, AC-SET-02 |
| V-04 | Purse, base price, increment and group prices > 0; purse ≥ squad size × lowest applicable price | "Each team needs at least 8 × 500 = 4,000 points to fill its squad, but the purse is 3,000." | BR-SET-03/04, C-04 |
| V-05 | Top-ups: max ≥ 0; if max > 0, points > 0 and fee ≥ 0 | "Top-up points must be more than 0 when top-ups are on." | BR-SET-05 |
| V-06 | Overs within bounds. Custom pattern: whole numbers ≥ 1, adding up to the overs, and the largest share no more than (overs − largest share) + 1, otherwise consecutive overs can't be avoided | "Pattern 3–1 can't be bowled in 4 overs without someone bowling consecutive overs." (3–1–1 in 5 overs is fine: Ravi–Aman–Ravi–Dev–Ravi) | BR-SET-06, BR-MAT-03/04 |
| V-07 | Playing side ≥ bowlers needed (fresh bowler every over = overs; custom = number of entries in the pattern) | "Fresh bowler every over needs 8 bowlers; the playing side is 6." | BR-MAT-05 |
| V-08 | Points: whole numbers 0–10 with Win > Loss. Tie-breakers: Points first, recorded draw last, the middle three in any order | "Points must always be the first tie-breaker." | C-10, C-12 |
| V-09 | Fee ≥ 0 | | C-30 |
| V-10 | Locked fields unchanged (§6) | "Locked because the auction started on 14 Dec 2026 at 19:05." | BR-SET-11c |
| V-11 | Team names and short codes unique within the tournament | "Kings is already used by team 2." | BR-SET-02 |

League-only fields are kept but ignored and hidden for knockout-only tournaments, and playoff fields are hidden unless the format is league plus playoffs.

### 5.2 Warnings (save allowed)
| ID | Warning |
|----|---------|
| W-01 | Playing side − 1 < bowlers needed: "A team playing one short couldn't complete the bowling pattern." (O-12 still open) |
| W-02 | Purse < squad size × highest group price: "If a team buys only Platinum players at 1,000, it can't fill its squad." |
| W-03 | A role's pool maximum is tight against the required pool (within 10%) |
| W-04 | Teams still have default names ("Team 7") |
| W-05 | Large tournament (more than 16 teams or a pool above 300): "Big tournament: 32 × 25 = 800 players and 496 league matches. Check you have enough match days." |

### 5.3 Impact numbers (recomputed instantly)
| Value | Formula | 6 × 8 example | After changing to 8 teams |
|-------|---------|---------------|---------------------------|
| Required approved pool | teams × squad | **48** | **64** |
| Role pool ranges | teams × min – teams × max | Bat 12–24, Bowl 12–24, AR 6–18 | Bat 16–32, Bowl 16–32, AR 8–24 |
| League matches (single / double) | n(n−1)/2 or n(n−1) | **15** (5 per team, 5 rounds) | **28** (7 per team, 7 rounds) |
| Playoff matches | Top-4 = 3, IPL = 4, Top-2 = 1 | 3 | 3 |
| Total matches (league plus playoffs) | league + playoffs | 18 | 31 |
| Knockout-only matches and rounds | n − 1; rounds by halving (odd count gives one bye) | 5 matches, 3 rounds | 7 matches, 3 rounds |
| Virtual points in the auction | teams × purse | 60,000 | 80,000 |
| Minimum spend to fill all squads at base price | pool × base price | 24,000 | 32,000 |
| Most extra points per team from top-ups | max × points per activation | 0 (off) | 0 |
| Bowlers needed per innings | overs (fresh) or pattern length | 5 | 5 |

These reproduce AC-SET-01 (48 → 64 pool, 15 → 28 matches) and AC-SET-02.

## 6. Lock matrix

A locked field returns 422 `FIELD_LOCKED` with a reason, and the screen shows a lock icon with the reason (BR-SET-11c).

| Settings | Lock point | Source |
|---------|-----------|--------|
| Format, team count, round-robin type, playoff format | Auction start | C-31 |
| Squad size, role limits, purse, base price, price groups, increment, top-up terms | Auction start | C-38 |
| Points values, tie-breaker order | First Official league result | C-10, C-12 |
| MVP points | First Official result | P-19 |
| Playing side, overs, bowling pattern, last-batter rule, solo run counting, free hit, tie policy | First toss in the tournament (per-match reduced overs still allowed, C-18) | C-61 |
| Registration fee | First verified payment | C-62 |
| Refund policy, photo required, outlook threshold, tournament name, team names and logos | Never (every change audited) | – |

Archived tournaments are entirely read-only.

## 7. Tournament progress and "next valid step"

`GET …/progress` collects checklist items from a `ProgressContributor` in each module. Module 1 contributes:

| Item | Done when |
|------|-----------|
| Settings complete and valid | No blocking violations |
| Teams named | No default names left (W-04) |
| Team logos | Optional; shows "4 of 6 added" |
| Scorer login created | Exists and is active |
| Viewer code and registration link ready | Always true once created |

`nextStep` is the first item that isn't done, with a link to the right screen, e.g. "Name your teams (2 still called Team 5 and Team 6)". Later modules add steps such as "Approve players: 31 of 48" and "Start the auction".

## 8. Screens (mobile-first, 360 px and up)

| # | Screen | Key behaviour | Empty and error states |
|---|-------|---------------|-----------------------|
| S1 | Sign in | Username, password with a show toggle; separate "I'm a scorer" tab | "Username or password is wrong." / lock-out time shown |
| S2 | Set your password | Forced at first login; live length check | Common-password warning |
| S3b | Admin: All tournaments | Owner, stage; **Delete permanently** asks for the typed name and a reason, shows "Creating export and backup…", then the file names | Export or backup failure: nothing is deleted, error shown |
| S3 | Admin: Organizers | List, **Add organizer**, **Reset password**, **Disable**. The temporary password appears once in a dialog with **Copy** and **Share on WhatsApp** | "No organizers yet. Add the first one." |
| S4 | My tournaments | Cards with name, stage and next step; **New tournament**; archived filter | "No tournaments yet. Create your first tournament." |
| S5 | Tournament switcher | Header drop-down showing the current tournament; switching changes the URL (`/t/{tid}/…`) | – |
| S6 | New tournament | Name; start from **Defaults**, **Copy from an earlier tournament** or **A template**; tick-box "Also copy team names and logos" | Duplicate-name message; template problems shown in setup |
| S6a | Templates | List, rename, delete; "Save settings as template" button on the setup screen | "No templates yet. Save one from any tournament's setup." |
| S7 | Setup | Sections: **Format**, **Teams and squads**, **Auction**, **Top-ups**, **Match rules**, **League and playoffs**, **Registration fee**. A sticky **Impact** panel (bottom sheet on phones) shows numbers with "48 → 64" changes. Errors appear inline at the field and in a summary; **Save** is disabled with the reasons listed. | Locked fields: lock icon with reason. Stale version: "Someone saved changes in another tab. Reload to see them." |
| S8 | Teams | Rename inline, short code, logo upload with crop preview, initials when there's no logo | Upload errors: too big, wrong type |
| S9 | Access | Viewer code (copy, regenerate with confirmation), registration link (copy, WhatsApp share), scorer login (create, reset, disable) | "No scorer login yet. Create one before match day." |
| S10 | Progress | Checklist with ticks and one highlighted **Next step** button | – |

Accessibility (PRD §6, WCAG 2.1 AA):
- Touch targets are at least 44 × 44 px, and number fields have steppers.
- Every error links to its field, and colour is never the only signal.
- Focus moves to the error summary when a save fails.

## 9. Project structure and conventions

```
bolibazz/
├── pom.xml                  Maven parent; `./mvnw package` builds web + app into one JAR
├── app/                     Spring Boot
│   └── src/main/java/com/bolibazz/
│       ├── shared/          errors (Problem Details), idempotency, audit, security config,
│       │                    TournamentAccessGuard, ProgressContributor, ids, clock
│       ├── identity/        users, admin, auth, scorer login, sessions
│       └── tournament/      tournament, rules (RulesValidator, ImpactCalculator), teams,
│                            images, price groups, access credentials, copy, progress
│   └── src/main/resources/db/migration/   V001__identity.sql, V002__tournament.sql, V003__audit_idempotency.sql
├── web/                     React + TypeScript + Vite PWA
│   └── src/ app/ api/ (generated types) features/{auth,admin,tournaments,setup,teams,access,progress} components/ lib/
├── api-tests/               Bruno collection: every endpoint, runnable locally or against staging (C-54)
├── deploy/                  docker-compose.yml, Caddyfile, backup.sh, restore.md
├── docs/                    existing documents
├── AGENTS.md                rules for anyone (human or AI) changing the code
└── .github/workflows/       ci.yml (build + all tests), deploy.yml (manual, needs approval)
```

**Coding standards (summary; the full text goes into AGENTS.md)**
- **Structure:** layers go controller → service → repository. Business rules sit in plain-Java domain classes. Transactions start in services, and entities never leave the service layer; the API uses records.
- **Dependencies:** constructor injection only, no field injection, no Lombok (Java records cover DTOs).
- **Isolation and messages:** every tournament-owned query takes `tournamentId`. User-facing messages are plain English, live with the rule that produces them, and are tested.
- **Database:** migrations are append-only, never edited after merge. Names are snake_case, with explicit constraints and indexes.
- **Frontend:** TypeScript strict mode, no `any`. Server state goes through TanStack Query, and the server is the authority for validation.

## 10. Tests and definition of done

| Level | What | Examples |
|------|------|---------|
| Unit (JUnit 5) | `RulesValidator`, `ImpactCalculator`, bowling-pattern check, copy and template rules, limit edges (1 and 33 teams rejected; 32 × 25 accepted, pool 800) | Table-driven: AC-SET-01 and AC-SET-02 exact messages; pattern 2–1–1 in 4 overs valid; 3–1–1 in 5 overs valid; 3–1 in 4 overs and 4–1–1 in 6 overs invalid; 8 teams single round-robin = 28 |
| Integration (Testcontainers, real PostgreSQL) | Locks, optimistic locking, isolation, audit, idempotency | AC-SET-04/05 (set `auction_started_at` / `first_official_league_result_at` in the test, then try an edit); organizer B gets 404 for A's tournament and team IDs; the same `Idempotency-Key` twice creates one tournament |
| API (MockMvc + Bruno collection, C-54) | Every endpoint called directly over HTTP, without the UI | Each module-1 acceptance criterion has an API test; the Bruno collection in `api-tests/` runs the same journey against a running server (local or staging) |
| Admin delete | C-64 | Delete with the wrong typed name → 422; simulated backup failure → nothing deleted; success → tombstone written, all child rows gone, export file re-imports as an identical tournament |
| Security | Auth flows | Lock-out after 5 failures; `PASSWORD_CHANGE_REQUIRED` gate; CSRF missing → 403; AC-ACC-05 old viewer code → 404; AC-ACC-10 old scorer session refused after reset; disabled organizer refused |
| Frontend (Vitest) | Forms, impact panel, error rendering | |
| End-to-end (Playwright) | Whole journey | Admin creates Vikas → Vikas signs in and sets a password → creates "Diwali Cup" → changes teams 6 → 8 and sees 64 and 28 → sets role maximums to 2/2/2 and sees the AC-SET-02 message → names teams, uploads a logo → creates the scorer login → copies settings into "Sunday League" and confirms no credentials were copied (AC-SET-03) |

**Module 1 is done when:**
- Every test above passes in CI.
- The security checklist is reviewed: no private fields in viewer responses, rate limits in place, CSRF on.
- The stack runs with `docker compose up` on a laptop.
- A backup and restore of a module-1 database has been performed once.
- You've accepted a demo of the end-to-end journey.

## 11. Decisions applied in this design (confirmed 2026-12-13)

| ID | Decision | Where in this design |
|----|---------|---------------------|
| C-59 | Copy from an earlier tournament **and** named templates | §3.4 `settings_template`, §4.3a, S6, S6a |
| C-60 | Team rows follow the team count, before the auction only | §4.5, S8 |
| C-61 | Match settings lock at the first toss | §6 |
| C-62 | Fee locks at the first verified payment | §6 |
| C-63 | Limits: teams 2–32, squad 2–25, overs 1–50 | V-01, V-02, W-05, unit tests |
| C-64 | Organizer deletes only before registrations; platform admin can delete any time after an automatic export and backup | §4.2, §4.3, `tournament_tombstone`, S3b, tests |

## 12. Still open, not blocking module 1

- **Module 4 (lineups):** O-12.
- **Module 5 (scoring):** O-13, O-14, O-15 and R-01.
- **Before the first deployment:** pick the free subdomain provider and verify its terms (C-58).
