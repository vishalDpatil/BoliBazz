# BoliBazz – Module 1 Implementation Notes (ownership and setup)

Version: 1.0
Date: 2026-12-13
Status: **Accepted by the owner on 2026-12-13 (C-66).** Not deployed anywhere; production deployment needs separate approval.
Implements: [04 module 1 LLD](04-module-1-ownership-and-setup-lld.md).

---

## 1. What is built

| Area | LLD |
|------|-----|
| Platform admin bootstrap; organizers: create, reset password, disable, enable (C-51) | §2, §4.2 |
| Sign-in, sign-out, forced password change, lock-out after 5 failures, per-address sign-in limit | §2, §4.1 |
| Sessions in PostgreSQL; a reset, disable or password change ends old sessions at once | §2 |
| CSRF cookie-to-header; `Idempotency-Key` on create; `If-Match` on updates; Problem Details errors | §4 |
| Tournaments: create from defaults, **copy from an earlier tournament**, or **a template**, with optional teams and logos (C-59, AC-SET-03) | §4.3 |
| Templates: save from setup, list, rename, delete; checked again when used | §4.3a |
| All settings with instant preview, validation V-01 to V-11, warnings W-01, W-02, W-04, W-05, lock matrix | §4.4, §5, §6 |
| Teams follow the team count (C-60); rename; **logos** (JPEG/PNG/WebP, 5 MB, centre-cropped to 256 × 256, metadata removed) | §4.5 |
| **Price groups** (add, change, remove; lowest price used in the purse check; locked at auction start, C-38) | §4.5 |
| Viewer code (regenerate), registration link, **scorer login** (create, reset, disable, enable) and scorer sign-in | §4.6 |
| **Archive / unarchive** (read-only), **organizer delete**, **admin all-tournaments list** and **admin delete** with export + backup first (C-64) | §4.2, §4.3 |
| Progress checklist and next step (settings, team names, logos, scorer login, access) | §7 |
| Screens S1–S10 including scorer sign-in tab, templates, price groups, logos, admin delete | §8 |
| **PWA**: web manifest, icons (normal + maskable + Apple), service worker with offline app shell | PRD |
| Bruno collection (`api-tests/`), Swagger UI, GitHub Actions `ci.yml`, AGENTS.md | §4, §9 |

## 2. PWA review

Before: the app was a plain website. There was no manifest, no icons and no service worker, so phones couldn't install it, and with no network it showed the browser's error page.

Changes:

| Change | Why |
|--------|-----|
| `manifest.json` with name, colours, `display: standalone`, 192/512 icons and a maskable icon | "Add to Home screen" / install prompt on Android and desktop Chrome; full-screen like an app |
| Apple touch icon and `apple-mobile-web-app-*` tags | Home-screen icon on iPhone |
| Service worker `sw.js`: screens network-first with a cached shell when offline; hashed `/assets` cache-first; **`/api` never cached** | The app opens at a ground with a weak signal; private organizer data and live scores are never stored on the phone |
| Registered in production builds only | `npm run dev` is never cached |
| `Cache-Control: no-cache` on static files | A new release shows on the next load |
| Fixed: `/icons/*.png` were being answered with the app page instead of the image | Found while testing the PWA; `PwaIT` now checks it |

Limits: a service worker needs HTTPS in production (localhost is exempt); the planned Caddy setup provides it. Offline, the screens open but data can't load (offline scoring is the open decision R-01).

## 3. Technical choices (no business rule changed)

| # | Choice | Why |
|---|--------|-----|
| T-1 | Tests and local runs use embedded PostgreSQL 17 instead of Docker/Testcontainers | Runs anywhere without Docker; same SQL and migrations |
| T-2 | Local start `mvnw -pl app spring-boot:test-run`, data in `app/.local-data`; a hard-stopped previous run is detected and cleaned up or reused | One command; survives a closed window |
| T-3 | `JdbcClient` with explicit SQL, no JPA | Every query visibly carries the tournament ID |
| T-4 | Viewer reads take the code on every request | Regenerating cuts old links off at once (AC-ACC-05) |
| T-5 | Wrong viewer codes are rate-limited per address; right codes always work | Spectators on shared venue Wi-Fi aren't blocked by someone's typo |
| T-6 | Logos are stored as PNG, not WebP | Java has no built-in WebP encoder; ~20–60 KB per logo. WebP uploads are accepted. |
| T-7 | Permanent admin delete needs `BOLIBAZZ_BACKUP_COMMAND` (e.g. `pg_dump …`); without it, delete is refused | C-64: nothing is deleted without an export and a backup. The local embedded PostgreSQL has no `pg_dump`, so admin delete is off locally; organizer delete works. |
| T-8 | Audit log append-only via a database trigger | Works whatever database user runs the app |

## 4. Test evidence

`mvnw verify` on 2026-12-13: **111 tests, 0 failures**, against a real PostgreSQL over real HTTP with sessions and CSRF. The Bruno journey (10 requests) also passes against a running app.

| Test class | Covers |
|---|---|
| `OwnershipIT` (17) | Owner-only access with 404s, CSRF, idempotent create (parallel), names per owner, admin-only endpoints, password gate, lock-out, session end on reset, 12-hour sessions |
| `ViewerIsolationIT` (5), `InvalidViewerCodeIT` (13) | Code shows one tournament, no private fields, read-only, bad/old/guessed codes, AC-ACC-05, rate limit that spares right codes |
| `CapacityIT` (9), `ImpactCalculatorTest` (10), `RulesValidatorTest` (22) | AC-SET-01, AC-SET-02, AC-SET-04, limits 2–32 / 2–25 / 1–50, 800-player edge, bowling patterns, team removal confirmation |
| `ReuseIT` (6) | **AC-SET-03**, copy with teams and logos, templates (save, use, rename, delete, private to owner, re-checked under current limits) |
| `PriceGroupsAndLogosIT` (9) | Price group CRUD, W-02, lowest price in V-04, removal refused if it breaks the purse check, lock and isolation; PNG and WebP logos to 256 × 256, no orphan images, fake/huge/broken files refused, over-limit uploads get a clear message, phone photos turned upright, team-count drop asks before losing a logo, viewer logos by code only |
| `ScorerLoginIT` (7) | Scorer for one tournament only, no organizer/admin access, **AC-ACC-10** reset ends the session, disable/enable, other organizer can't manage it, unique usernames, progress step |
| `LifecycleIT` (7) | Archive read-only, organizer delete removes everything, organizer disable, admin list without private data, admin delete: exact name, backup failure deletes nothing, success writes export + tombstone and ends the scorer session |
| `PwaIT` (1) | Manifest, service worker and icons served as files |

## 5. Added after review (2026-12-13)

- **C-65 lock-out per device** (owner chose option B): wrong passwords lock that username on that device only; unknown usernames are counted the same way. `PasswordCheckTest` (4). Counters live in server memory (one server); V005 removed the old account-wide columns.
- **API types generated from the server**: `web/openapi.json` is the contract, `npm run build` generates `web/src/generated/api-types.ts` from it, and `ApiContractIT` fails if the server API and the contract differ. To accept an intended change: `mvnw -pl app test -Dskip.web=true -Dtest=ApiContractIT -Dbolibazz.updateApi=true`.
- **Real-browser demo**: 17-step phone-size journey in Chromium, all passing, screenshots in [docs/demo/module-1](../demo/module-1/README.md). It found and fixed one phone layout problem (the Impact panel hid the form; now a one-line bar).

Accepted 2026-12-13 (C-66). Moved to module 7 (staging): Docker Compose and the backup/restore drill. Not yet confirmed: a run on Windows.

## 6. How to review

1. `.\mvnw.cmd -pl app spring-boot:test-run` → <http://localhost:8080>, sign in as `admin` / `change-me-first`, set a password.
2. **Admin**: add an organizer, then disable and enable them.
3. Create "Diwali Cup" → **Setup**: change teams 6 → 8 and watch "48 → 64"; add a Platinum price group at 2,000 and read the warning; **Save settings as template**.
4. **Teams**: rename Team 1 to Kings / KNG and add a logo. **Access**: create the scorer login, then sign in with it in a private window using the "I'm a scorer" tab.
5. Create "Sunday League" from the template with teams ticked: Kings and its logo come across; the viewer code and scorer don't.
6. On a phone on the same Wi-Fi, open `http://<your laptop IP>:8080/v/<code>`. To try installing, use Chrome on the laptop: the install icon appears in the address bar.
7. `.\mvnw.cmd verify` reruns all 111 tests. `api-tests/` runs with Bruno (see `collection.bru`).
