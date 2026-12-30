# Screen comparison checkpoint

All 39 rows have a Chromium capture. The six-team knockout and completed views were exercised separately from the live rehearsal. All ten supplied reference sheets were reviewed together. Navy, saffron, white cards and mobile navigation are shared across the new theme. Captures document the states exercised with synthetic data. **Full reference-sheet artwork parity is still partial** — the reference sheets include artwork, poses and compositions beyond this functional review, and screenshot coverage does not prove artwork parity. Captures are local Chromium evidence in the ignored workspace. A capture may show only one state. Post-fix recaptures for screens `03`, `04`, `36`, `37` and new 1440 px captures for `03`, `21`, `28` remain pending outside the sandbox (Docker named pipe denied inside sandbox).

| ID | Concept | Implementation and remaining comparison | Capture in pixels |
|---|---|---|---|
| 01 | Tournament entry and QR access | Viewer code and public QR sharing. Entry captured, camera handoff untested. | [360](../tmp/screens6/01-360.png) [768](../tmp/screens2/01-768.png) [1440](../tmp/screens6/01-1440.png) |
| 02 | Player registration | RegistrationFormPage and organizer form. API and component tests only. | [360](../tmp/screens5/02-360.png) [1440](../tmp/screens5/02-1440.png) |
| 03 | Registration and payment status | Submission receipt shows payment pending, cash instructions, and a private bookmarkable status link (`X-Status-Token` header) for returning payment-status lookups (`/r/:token/status`). | [360](../tmp/screens5/03-360.png) |
| 04 | Player profile | Dedicated public player profile links to the squad, downloadable card, and personal statistics (batting, bowling, fielding, MVP, match breakdown) sourced from official leaderboards. Private player accounts remain outside viewer scope. | [360](../tmp/screens6/04-360.png) [1440](../tmp/screens6/04-1440.png) |
| 05 | Viewer homepage | ViewerOverviewPage with mobile navigation and champions wall. | [360](../tmp/screens6/05-360.png) [768](../tmp/screens2/05-768.png) [1440](../tmp/screens6/05-1440.png) |
| 06 | Match listing and schedule | PublicFixturesPage with completed fixtures. Live schedule changes unverified. | [360](../tmp/screens6/06-360.png) [768](../tmp/screens2/06-768.png) [1440](../tmp/screens6/06-1440.png) |
| 07 | Live match scorecard | Live scorecard sampled during the opening innings. | [360](../tmp/screens5/07-360.png) [1440](../tmp/screens5/07-1440.png) |
| 08 | Live commentary | Dedicated commentary links back to the scorecard. At both widths, the first delivery appeared on the open commentary page without reloading. | [360](../tmp/screens6/08-360.png) [1440](../tmp/screens6/08-1440.png) |
| 09 | Teams listing | PublicSquadsPage with team listings. | [360](../tmp/screens6/09-360.png) [768](../tmp/screens2/09-768.png) [1440](../tmp/screens6/09-1440.png) |
| 10 | Team details and squad | Dedicated team detail with active roster, captain and links to player profiles. | [360](../tmp/screens6/10-360.png) [1440](../tmp/screens6/10-1440.png) |
| 11 | Points table | Standings and qualification outlook. Wide table scrolls horizontally. | [360](../tmp/screens6/11-360.png) [768](../tmp/screens2/11-768.png) [1440](../tmp/screens6/11-1440.png) |
| 12 | Statistics and leaderboards | LeaderboardsPanel includes fielding. Official fielding totals tested separately. | [360](../tmp/screens6/12-360.png) [768](../tmp/screens2/12-768.png) [1440](../tmp/screens6/12-1440.png) |
| 13 | Organizer dashboard | Tournament list and creation entry. Mobile header revised. | [360](../tmp/screens6/13-360.png) [1440](../tmp/screens6/13-1440.png) |
| 14 | Tournament creation | Creation form anchored from organizer dashboard. | [360](../tmp/screens5/14-360.png) [1440](../tmp/screens5/14-1440.png) |
| 15 | Tournament rules and settings | SetupPage. Saved six-team configuration in rehearsal. | [360](../tmp/screens6/15-360.png) [1440](../tmp/screens6/15-1440.png) |
| 16 | Player approval and payment verification | ApplicantsPage. Payment confirmation and 48 approvals exercised through API. | [360](../tmp/screens6/16-360.png) [1440](../tmp/screens6/16-1440.png) |
| 17 | Draw configuration | Draw setup with participant choices. | [360](../tmp/screens5/17-360.png) [1440](../tmp/screens5/17-1440.png) |
| 18 | Owner selection | Organizer draws an owner slip before issuing a step-specific invitation. | [360](../tmp/screens5/18-360.png) [1440](../tmp/screens5/18-1440.png) |
| 19 | Team selection | Team selection before the team is revealed. | [360](../tmp/screens5/19-360.png) [1440](../tmp/screens5/19-1440.png) |
| 20 | Grand team reveal | Revealed team has a dedicated visual panel within the draw. | [360](../tmp/screens5/20-360.png) [1440](../tmp/screens5/20-1440.png) |
| 21 | Owner invitation and participation | Organizer issues a five-minute QR link for one digital selection. Phone browser rehearsal and API tests pass. Physical camera handoff pending. | [360](../tmp/screens2/21-360.png) |
| 22 | Captain selection | Captain selection after team reveal. | [360](../tmp/screens5/22-360.png) [1440](../tmp/screens5/22-1440.png) |
| 23 | Captain reveal | Selected captain displayed before the organizer confirms the allocation. | [360](../tmp/screens5/23-360.png) [1440](../tmp/screens5/23-1440.png) |
| 24 | Final allocation summary | Completed allocation list within the organizer draw. | [360](../tmp/screens5/24-360.png) [1440](../tmp/screens5/24-1440.png) |
| 25 | Auction setup | Pre-auction organizer controls. | [360](../tmp/screens5/25-360.png) [1440](../tmp/screens5/25-1440.png) |
| 26 | Organizer auction console | Active organizer lot and bidding controls. | [360](../tmp/screens5/26-360.png) [1440](../tmp/screens5/26-1440.png) |
| 27 | Viewer live auction | Viewer follows the active auction lot. | [360](../tmp/screens5/27-360.png) [1440](../tmp/screens5/27-1440.png) |
| 28 | SOLD celebration and squad update | Projector celebration after a live bid is confirmed sold. | [360](../tmp/screens5/28-360.png) |
| 29 | Match setup | Toss after both lineups are set. | [360](../tmp/screens5/29-360.png) [1440](../tmp/screens5/29-1440.png) |
| 30 | Live scoring console | Organizer live scoring console after the first ball. | [360](../tmp/screens5/30-360.png) [1440](../tmp/screens5/30-1440.png) |
| 31 | Wicket and fielder selection | Wicket controls with catcher selection. | [360](../tmp/screens5/31-360.png) [1440](../tmp/screens5/31-1440.png) |
| 32 | Delivery history and fielding statistics | Ball history and fielding section. Historical events retain unknown fielders. | [360](../tmp/screens5/32-360.png) [1440](../tmp/screens5/32-1440.png) |
| 33 | Fixture generation | Organizer fixture regeneration confirmation. | [360](../tmp/screens5/33-360.png) [1440](../tmp/screens5/33-1440.png) |
| 34 | Knockout bracket | Six-team knockout bracket generated in a separate synthetic tournament. | [360](../tmp/screens6/34-360.png) [1440](../tmp/screens6/34-1440.png) |
| 35 | Match result | Official scorecard displays winner, suppresses chase prompts. | [360](../tmp/screens6/35-360.png) [768](../tmp/screens2/35-768.png) [1440](../tmp/screens6/35-1440.png) |
| 36 | Champion and tournament awards | Dedicated awards view shows the champion, official leaderboard leaders, and key leader stats. Mobile `.stat-card dd` margin and ≤420 px single-column grid fixed; recapture pending. | [360](../tmp/screens6/36-360.png) [1440](../tmp/screens6/36-1440.png) |
| 37 | Full-screen team and captain reveal | Organizer reveal captured in browser fullscreen. Public live reveal (`GET /api/v1/viewer/{code}/captain-draw` rendered on `/v/:code/big-screen`) and client-side PNG poster export are implemented. Fullscreen bottom-caption clipping fixed in `chitthi.css`; recapture pending. | [360](../tmp/screens5/37-360.png) [1440](../tmp/screens5/37-1440.png) |
| 38 | Full-screen live auction | Projector during an active lot. | [360](../tmp/screens5/38-360.png) [1440](../tmp/screens5/38-1440.png) |
| 39 | Full-screen live scoreboard | Projector during a live match. Official result was covered in the earlier rehearsal. | [360](../tmp/screens5/39-360.png) [768](../tmp/screens2/39-768.png) [1440](../tmp/screens5/39-1440.png) |

