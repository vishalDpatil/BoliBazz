# BoliBuzz 2.0 release review

**Partial implementation. Hold production release.** Work is on feature/bolibuzz-2.0. The latest JAR runs at http://localhost:18082 in a separate Docker project network. The original service at http://localhost:8080 and its database were left in place. No public deployment or push.

| Workstream | Status | Evidence and outstanding work |
|---|---|---|
| Analysis | Partial | Inventory, rule conflicts, Docker, auction, scoring and UI reviewed. Exhaustive audit pending. |
| Backend simplification | Partial | One query for the round-two pool instead of three plus one per remaining unsold player. Reused team data and official snapshots. |
| Frontend | Partial | Shared navy and saffron theme, mobile navigation, QR sharing, official winners, responsive header. Fixed fullscreen chitthi reveal clipping (`chitthi.css`), mobile awards card `<dd>` margin alignment and leader stat values (`theme.css`, `PublicAwardsPage.tsx`). Supporting screens still need full reference-artwork review. |
| 39 concepts | Partial | [Screen matrix](UI_SCREEN_MATRIX.md) records all concepts. All 39 concepts have Chromium captures; sampled captures reviewed visually. Updated screens 03, 04, 36, and 37 need fresh post-fix captures, and 03/21/28 lack 1440 px captures (Docker preview unreachable inside sandbox). Full reference-sheet artwork parity remains **partial** — screenshot coverage does not prove artwork parity. |
| Rules | Partial | [Rule matrix](BUSINESS_RULE_MATRIX.md) covers changes. Retained confirmed scoring rules. |
| Captains and draw | Partial | Manual and digital modes persist staged selections. Private owner invitations delegate one digital slip. Public live reveal (`GET /api/v1/viewer/{code}/captain-draw` on `/v/:code/big-screen`) and client-side PNG poster export (`drawPoster.ts`) are implemented. |
| Auction and scoring | Partial | Captain purchase, withdrawal, role and purse checks, fielding credits and leaderboards. Check correction reassignment and end-to-end special deliveries. |
| Database | Partial | V022 through V025 applied in verification. Verify upgrade on a production-like copy and test restore before release. |
| Docker | Partial | JAR mounted read-only into existing image, health confirmed, isolated PostgreSQL, restart verification. Clean image rebuild and production deployment unverified. |
| Coverage | Below target | [Test report](TEST_REPORT.md) records 488 Java (prior run; Maven blocked in sandbox by `C:\Users\Vishal\.m2\settings.xml` Access Denied) and **187 web tests passed**. Web statements (**95.14%**) and both line targets (95.21% Java, **96.97% web**) meet 95%. Branch (85.54% Java, **86.12% web**) and web function (**93.01%**) gates remain below the untouched 95% thresholds. |
| Parallel implementation | Completed | Separate draw, scoring and design work followed by integration and retests. Concurrent builds required isolation. |
| Independent evaluation | Partial | [Role review](ROLE_REVIEW.md) records ratings and limits. Official chase, mobile overlap, tab contrast and brand label corrected after review. Human usability studies remain outstanding. |

## Measurements

Java, TypeScript, TSX, CSS and SQL grew from 409 files and 65,837 lines to 424 files and 67,194 lines including generated types and tests. One web dependency added for QR encoding. Entry JS changed from 319.07 to 319.25 kB, gzip 100.09 to 100.17 kB. The isolated Spring app started in 11.462 seconds on the initial rehearsal image and 10.415 seconds on the last run. These are individual observations. Comparable duplicate-code, request-count and baseline coverage measurements were unavailable.

## Operating notes

On an isolated local server, set BASE, BOLIBAZZ_AUDIT_USERNAME and BOLIBAZZ_AUDIT_PASSWORD for an existing test organizer. Set REHEARSAL_DRAW=yes and REHEARSAL_OWNER_INVITES=yes to include owner participation, then run python e2e/journeys/module7_rehearsal.py. This creates a new synthetic tournament. Keep the output JSON private. Use the verify mode with its tournament ID and viewer code after restart. Avoid running data-generating tests against real tournaments.

For organizers, open Auction before bidding, expand Chitthi draw, enter distinct owners and select approved captains. Choose physical or digital mode. Review each reveal before saving. Closing discards unfinished selections and keeps committed assignments. For scorers, select the fielding player for a catch or the keeper for a stumping. Check credited totals in Fielding. Existing historical dismissals cannot be attributed automatically.
