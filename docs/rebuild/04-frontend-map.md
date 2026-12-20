# 04 — Frontend map (React 19 + Vite 6 + TypeScript 5.7 + TanStack Query 5 + React Router 7)

Generated from `web/src`. No UI library: plain CSS design system in `styles.css` (+ feature CSS). Built by Maven (frontend-maven-plugin) into `app/target/classes/static`, served by Spring as a single JAR; `SpaController` forwards unknown non-API paths to `index.html`. PWA (manifest + service worker + icons).

## Routes (`src/App.tsx`)

```tsx
if (!me.data) return <Navigate to="/login" replace state={{ from: location.pathname }} />;
if (me.data.mustChangePassword) return <Navigate to="/change-password" replace />;
if (me.data.roles.includes('SCORER')) return <Navigate to="/scorer" replace />;
<Routes>
<Route path="/login" element={<LoginPage />} />
<Route path="/change-password" element={<ChangePasswordPage />} />
<Route path="/v" element={<ViewerEntryPage />} />
<Route path="/v/:code/big-screen" element={<BigScreenPage />} />
<Route path="/v/:code" element={<ViewerLayout />}>
<Route index element={<ViewerOverviewPage />} />
<Route path="auction" element={<ViewerAuctionPage />} />
<Route path="squads" element={<PublicSquadsPage />} />
<Route path="fixtures" element={<PublicFixturesPage />} />
<Route path="standings" element={<PublicStandingsPage />} />
<Route path="leaderboards" element={<PublicLeaderboardsPage />} />
<Route path="exports" element={<PublicExportsPage />} />
<Route path="matches/:matchId" element={<PublicScorecardPage />} />
<Route path="/r/:token" element={<RegistrationFormPage />} />
<Route path="/" element={<RequireOrganizer><TournamentsPage /></RequireOrganizer>} />
<Route path="/admin" element={<RequireOrganizer><AdminPage /></RequireOrganizer>} />
<Route path="/templates" element={<RequireOrganizer><TemplatesPage /></RequireOrganizer>} />
<Route path="/scorer" element={<ScorerHomePage />} />
<Route path="/scorer/matches/:matchId/scoring" element={<LiveScoringPage scope="scorer" />} />
<Route path="/t/:tid" element={<RequireOrganizer><TournamentLayout /></RequireOrganizer>}>
<Route index element={<Navigate to="setup" replace />} />
<Route path="setup" element={<SetupPage />} />
<Route path="teams" element={<TeamsPage />} />
<Route path="applicants" element={<ApplicantsPage />} />
<Route path="access" element={<AccessPage />} />
<Route path="auction" element={<AuctionControlPage />} />
<Route path="auction-history" element={<AuctionHistoryPage />} />
<Route path="squads" element={<SquadsPage />} />
<Route path="fixtures" element={<FixturesPage />} />
<Route path="fixtures/:matchId/lineup/:teamId" element={<LineupPickerPage />} />
<Route path="matches/:matchId/scoring" element={<LiveScoringPage scope="organizer" />} />
<Route path="matches/:matchId/corrections" element={<CorrectionReviewPage />} />
<Route path="standings" element={<StandingsPage />} />
<Route path="leaderboards" element={<LeaderboardsPage />} />
<Route path="exports" element={<ExportsPage />} />
<Route path="*" element={<main className="page"><h1>Page not found</h1><a href="/">Go home</a></main>} />
```

## Files

For each file: purpose comment, exports, React Query keys, API endpoints called.

### `App.tsx`
Organizer screens: signed in, password already changed.
- exports: `App`

### `api.ts`
Multipart upload with the CSRF header (used for logos and applicant photos).
- exports: `Violation`, `ApiError`, `api`, `newKey`, `upload`, `submitMultipart`, `Me`, `NextStep`, `TournamentSummary`, `TournamentDetail`, `Rules`, `RuleValue`, `Impact`, `Lock`, `RulesView`, `Preview`, `Team`, `PriceGroup`, `TemplateSummary`, `Credentials`, `Access`, `PublicSummary`, `OrganizerRow`, `AdminTournament`, `RegistrationInfo`, `RegisterResult`, `Applicant`, `BulkApproveResult`, `AlreadyRecorded`, `PoolStatus`, `ReplacementCandidate`, `RefundView`, `AuctionStateView`, `AuctionTeamView`, `AuctionEventView`, `AuctionCloseResult`, `PublicAuctionView`, `PublicSquadView`, `SquadView`, `SquadMemberView`, `SquadPurseEntryView`, `SquadReplacementCandidate`, `SquadAlreadyRecorded`, `SquadReplaceResult`, `MatchView`, `RegenerateResult`, `EligiblePlayerView`, `LineupSubmitResult`, `PublicMatchView`, `PublicFixturesView`, `MatchScoringView`, `PublicMatchScoringView`, `CorrectionRequestView`, `DeliveryView`, `StandingsRow`, `StandingsDetailView`, `StandingsDetailedRowView`, `StandingsTiedGroupView`, `QualificationOutlookView`, `TeamOutlookView`, `LeaderboardsView`, `PlayerMatchLine`, `TopPerformer`
- endpoints: `/api/v1/auth/`, `/api/v1/auth/me`, `/api/v1/viewer/`

### `components.tsx`
Stadium-broadcast brand crest + wordmark.
- exports: `BrandMark`, `SignOutButton`, `TempPassword`, `TeamBadge`
- endpoints: `/api/v1/auth/logout`

### `features/access/AccessPage.tsx`
- exports: `AccessPage`
- query keys: `['access', tid]`, `['tournaments']`
- endpoints: `/api/v1/tournaments/{…}/access`, `/api/v1/tournaments/{…}/access/scorer{…}`, `/api/v1/tournaments/{…}/access/viewer-code/regenerate`

### `features/admin/AdminPage.tsx`
- exports: `AdminPage`
- query keys: `['admin-tournaments']`, `['organizers']`
- endpoints: `/api/v1/admin/organizers`, `/api/v1/admin/organizers/{…}/disable`, `/api/v1/admin/organizers/{…}/enable`, `/api/v1/admin/organizers/{…}/reset-password`, `/api/v1/admin/tournaments`, `/api/v1/admin/tournaments/{…}/delete`

### `features/applicants/ApplicantLedgers.tsx`
- exports: `ReplacementList`, `RefundsLedger`
- query keys: `['refunds', tid]`, `['replacement-list', tid]`
- endpoints: `/api/v1/tournaments/{…}/applicants/refunds`, `/api/v1/tournaments/{…}/applicants/replacement-list`

### `features/applicants/ApplicantRow.tsx`
- exports: `ApplicantRow`
- query keys: `['applicants', tid]`, `['pool', tid]`, `['price-groups', tid]`, `['refunds', tid]`, `['replacement-list', tid]`
- endpoints: `/api/v1/tournaments/{…}/applicants/{…}{…}`, `/api/v1/tournaments/{…}/price-groups`

### `features/applicants/ApplicantsPage.tsx`
S13-S17: organizer applicant pipeline (list, approval, edit, close, refunds). LLD 07 §6-7.
- exports: `ApplicantsPage`
- query keys: `['applicants', tid, filter]`, `['applicants', tid]`, `['pool', tid]`, `['price-groups', tid]`, `['replacement-list', tid]`
- endpoints: `/api/v1/tournaments/{…}/applicants${filter ? `, `/api/v1/tournaments/{…}/applicants/bulk-approve`, `/api/v1/tournaments/{…}/applicants/pool`, `/api/v1/tournaments/{…}/price-groups`

### `features/applicants/RegistrationFormPage.tsx`
S11/S12: the public registration form (BR-REG-01, 02, 06). No sign-in; the link token is the only key.
- exports: `RegistrationFormPage`
- query keys: `['registration', token]`
- endpoints: `/api/v1/register/${encodeURIComponent(token ?? `

### `features/applicants/shared.ts`
- exports: `STATUSES`, `STATUS_LABEL`, `eligibleRoles`

### `features/auction/AuctionControlPage.tsx`
S18: auction control, organizer, phone and laptop. "Tap a team": one tap on a team tile records that team's bid at the lot's next valid amount; no amount entry or confirmation for a bid (LLD §B.6).
- exports: `AuctionControlPage`
- query keys: `['auction', tid]`, `['fixtures', tid]`, `['rules', tid]`, `['squads', tid]`, `['tournament', tid]`, `['tournaments']`
- endpoints: `/api/v1/tournaments/{…}/auction`, `/api/v1/tournaments/{…}/auction/reset`, `/api/v1/tournaments/{…}/auction/start`, `/api/v1/tournaments/{…}/auction{…}`, `/api/v1/tournaments/{…}/squads`

### `features/auction/AuctionHistoryPage.tsx`
S19: auction history, organizer. Filterable by type, team, amount, actor, time (AC-RND-06). LLD §B.6. Pages through `afterSeq` (same cursor the viewer screens use) so a large tournament's full history loads, instead of silently stopping at the first page.
- exports: `AuctionHistoryPage`
- endpoints: `/api/v1/tournaments/{…}/auction/history?afterSeq={…}&limit={…}`

### `features/auction/BigScreenMatchView.tsx`
P-15 / BR-DSP-05: 1080p-readable match scoreboard Big Screen mode with zero controls.
- exports: `BigScreenMatchView`
- query keys: `['public-scoring', base]`
- endpoints: `/api/v1/viewer/{…}/matches/{…}/scoring`

### `features/auction/BigScreenPage.tsx`
S23 (enhanced for Module 6): big screen `/v/{code}/big-screen`. Read-only, zero controls (AC-DSP-03), Wake Lock when supported, "Reconnecting..." banner on SSE drop (E-46).
- exports: `BigScreenPage`
- query keys: `['public-fixtures', code]`
- endpoints: `/api/v1/viewer/{…}/auction?afterSeq={…}`, `/api/v1/viewer/{…}/fixtures`

### `features/auction/FinishedSquadCycle.tsx`
BR-DSP-04: after the auction finishes, cycle each team's squad every 10 s.
- exports: `FinishedSquadCycle`
- query keys: `['public-squads', code]`
- endpoints: `/api/v1/viewer/{…}/squads`

### `features/auction/ReplacementDialog.tsx`
S21: replacement dialog. Candidate list with allowed/blocked roles and reasons; confirm shows the refund/charge amounts (BR-WDR-03: refund = the withdrawn member's sale price, charge = the default base price, per SquadService.replace). LLD §B.6.
- exports: `ReplacementDialog`
- query keys: `['replacement-candidates', tid, memberId]`, `['rules', tid]`
- endpoints: `/api/v1/tournaments/{…}/rules`, `/api/v1/tournaments/{…}/squads/members/{…}/replace`, `/api/v1/tournaments/{…}/squads/members/{…}/replacement-candidates`

### `features/auction/SquadsPage.tsx`
S20: squads, organizer. Per-team cards, purse history drawer, withdraw / find replacement. LLD §B.6.
- exports: `SquadsPage`
- query keys: `['auction', tid]`, `['purse-history', tid, team.id]`, `['squads', tid]`
- endpoints: `/api/v1/tournaments/{…}/auction`, `/api/v1/tournaments/{…}/exports/cards/players/{…}.png`, `/api/v1/tournaments/{…}/exports/cards/teams/{…}.png`, `/api/v1/tournaments/{…}/squads`, `/api/v1/tournaments/{…}/squads/members/{…}/withdraw`, `/api/v1/tournaments/{…}/squads/teams/{…}/purse-history`

### `features/auction/ViewerAuctionPage.tsx`
S22: viewer auction, phone, public/no-auth. Live-updated via ViewerLayout SSE stream (`public-auction`).
- exports: `ViewerAuctionPage`
- query keys: `['public-auction', code]`, `['public-squads', code]`
- endpoints: `/api/v1/viewer/${encodeURIComponent(code ?? `

### `features/auction/shared.test.ts`

### `features/auction/shared.ts`
Shared bits for the module-3 screens (S18-S23), LLD §B.6.
- exports: `ROLE_LABEL`, `EVENT_LABEL`, `BANNER_TYPES`, `BLOCKED_LABEL`, `usePolling`, `setProgressText`, `bannerText`

### `features/auth/ChangePasswordPage.tsx`
- exports: `ChangePasswordPage`
- query keys: `['me']`
- endpoints: `/api/v1/auth/change-password`

### `features/auth/LoginPage.tsx`
- exports: `LoginPage`
- endpoints: `/api/v1/auth/login`, `/api/v1/auth/scorer/login`

### `features/auth/useMe.ts`
- exports: `useMe`
- query keys: `['me']`
- endpoints: `/api/v1/auth/me`

### `features/exports/ExportsPage.tsx`
S33: organizer exports (Squads PDF, organizer-only Excel workbook, team & player share cards).
- exports: `ExportsPage`
- query keys: `['squads', tid]`
- endpoints: `/api/v1/tournaments/{…}/exports/cards/players/{…}.png`, `/api/v1/tournaments/{…}/exports/cards/teams/{…}.png`, `/api/v1/tournaments/{…}/exports/jersey-orders.xlsx`, `/api/v1/tournaments/{…}/exports/squads.pdf`, `/api/v1/tournaments/{…}/exports/workbook.xlsx`, `/api/v1/tournaments/{…}/squads`

### `features/exports/PublicExportsPage.tsx`
S37: public viewer exports (`/v/{code}/exports`): squads PDF + PNG share cards only (P-16, no Excel).
- exports: `PublicExportsPage`
- query keys: `['public-squads', code]`
- endpoints: `/api/v1/viewer/{…}/exports/squads.pdf`, `/api/v1/viewer/{…}/squads`

### `features/fixtures/ChampionsWall.tsx`
Shared Tournament Champions Wall shown whenever the Final match is OFFICIAL with a winner.
- exports: `ChampionsWallProps`, `ChampionsWall`

### `features/fixtures/FixturesPage.tsx`
S24: fixtures list, organizer. Round-robin table or knockout/playoff bracket grouped by round; inline edit of date/time/court; regenerate with impact; walkover per unplayed fixture. LLD §B.6.
- exports: `FixturesPage`
- query keys: `['fixtures', tid]`, `['rules', tid]`
- endpoints: `/api/v1/tournaments/{…}/fixtures`, `/api/v1/tournaments/{…}/fixtures/regenerate`, `/api/v1/tournaments/{…}/fixtures/{…}`, `/api/v1/tournaments/{…}/rules`

### `features/fixtures/LineupPickerPage.tsx`
S25: lineup picker, organizer. Checklist of the team's active squad; live count vs required/accepted size; inline bowling-pattern feedback; submit disabled until feasible. LLD §B.6.
- exports: `LineupPickerPage`
- query keys: `['eligible-players', tid, matchId, teamId]`, `['fixtures', tid]`, `['rules', tid]`
- endpoints: `/api/v1/tournaments/{…}/fixtures`, `/api/v1/tournaments/{…}/fixtures/{…}/lineups/{…}`, `/api/v1/tournaments/{…}/fixtures/{…}/lineups/{…}/eligible-players`, `/api/v1/tournaments/{…}/rules`

### `features/fixtures/PlayoffBracket.tsx`
Visual Playoff Bracket Tree for TOP2, TOP4 (SF1/SF2/Final), and IPL (Q1/Eliminator/Q2/Final) stages.
- exports: `PlayoffBracketProps`, `PlayoffBracket`

### `features/fixtures/PublicFixturesPage.tsx`
S26: public fixtures / bracket, `/v/{code}/fixtures`. Read-only version of S24's data; placeholders shown as "1st place v 4th place" / "Winner SF1" until filled. LLD §B.6.
- exports: `PublicFixturesPage`
- query keys: `['public-fixtures', code]`
- endpoints: `/api/v1/viewer/${encodeURIComponent(code ?? `

### `features/fixtures/WalkoverDialog.tsx`
Walkover dialog, part of S24. Present team or both-absent, with a reason (BR-INT-05/06). LLD §B.6.
- exports: `WalkoverDialog`
- endpoints: `/api/v1/tournaments/{…}/fixtures/{…}/walkover`

### `features/fixtures/shared.ts`
Shared bits for the module-4 screens (S24-S26), LLD §B.6.
- exports: `STAGE_LABEL`, `STATUS_LABEL`, `previewBowlingFeasibility`, `previewHeadcount`

### `features/scoring/BallHistoryList.tsx`
- exports: `BallHistoryList`

### `features/scoring/CorrectionReviewPage.tsx`
S29: organizer correction review. Original vs proposed, approve/reject; a second, distinct void-approval prompt (C-70) when `requiresVoidApproval` is set; return/confirm scorecard; reopen an Official result. LLD §B.6.
- exports: `CorrectionReviewPage`
- query keys: `['deliveries', base]`, `['scoring', base]`
- endpoints: `/api/v1/tournaments/{…}/matches/{…}/scoring`

### `features/scoring/LiveScoringPage.tsx`
S27: scorer live-scoring screen (also used by the organizer acting as scorer, BR-ACC-03b — same component, only the base path differs). Toss, the 7-control pad, free-hit banner, C-69 repeat-bowler confirmation, suspend/resume, pending-correction banner blocking new balls (BR-COR-02), submit scorecard. LLD §B.6.
- exports: `LiveScoringPage`
- query keys: `['deliveries', base]`, `['scorer-me']`, `['scoring', base]`
- endpoints: `/api/v1/scorer/matches/{…}/scoring`, `/api/v1/scorer/me`, `/api/v1/tournaments/{…}/matches/{…}/scoring`

### `features/scoring/PublicScorecardPage.tsx`
S30 (enhanced for Module 6): viewer live scorecard + batting/bowling cards (A-07) + Top performer (AC-LDR-06) + ball history, driven by SSE invalidation (ViewerLayout) with 5 s polling fallback.
- exports: `PublicScorecardPage`
- query keys: `['public-deliveries', base]`, `['public-scoring', base]`, `['public-standings', code]`
- endpoints: `/api/v1/viewer/{…}/matches/{…}/scoring`, `/api/v1/viewer/{…}/standings`

### `features/scoring/ScorecardPanels.tsx`
- exports: `MatchBatterLine`, `MatchBowlerLine`, `buildInningsSeries`, `resolveInningsTeamIds`, `MomentumSparkline`, `InningsCard`, `BattingTable`, `BowlingTable`

### `features/scoring/ScorerHomePage.tsx`
S27 entry: Scorer Match Center with live SSE updates, Champions Wall, and direct match scoring links.
- exports: `ScorerHomePage`
- query keys: `['scorer-fixtures']`, `['scorer-me']`
- endpoints: `/api/v1/scorer/fixtures`, `/api/v1/scorer/me`

### `features/scoring/SuperOverDialog.tsx`
S28: Super Over setup, part of the live-scoring screen for a tied match. Nominate 3 batters + 1 bowler per team; called again for each repeat round on a further tie (BR-SO-03) — same form, new nominations. LLD §B.6.
- exports: `SuperOverDialog`

### `features/scoring/TossForm.tsx`
- exports: `TossForm`

### `features/scoring/offlineBallQueue.test.ts`
- endpoints: `/api/v1/scorer/matches/m1/scoring`

### `features/scoring/offlineBallQueue.ts`
Flushes queued balls in FIFO order using each item's original Idempotency-Key and chaining the latest server version into If-Match.
- exports: `QueuedBall`, `StorageLike`, `queueStorageKey`, `readOfflineQueue`, `writeOfflineQueue`, `enqueueOfflineBall`, `isNetworkFailure`, `FlushResult`, `flushOfflineQueue`

### `features/scoring/shared.test.ts`

### `features/scoring/shared.ts`
Shared bits for the module-5 screens (S27-S30), LLD §B.6.
- exports: `CONTROL_LABEL`, `CONTROLS`, `DISMISSAL_LABEL`, `MATCH_STATUS_LABEL`, `CLASSIFICATION_LABEL`, `nextOverNumber`, `inningsLabel`, `oversDisplay`

### `features/setup/ImpactBar.tsx`
- exports: `ImpactBar`

### `features/setup/RuleField.tsx`
- exports: `RuleField`

### `features/setup/SetupExtras.tsx`
Optional price groups (BR-SET-04): a group price replaces the base price for its players.
- exports: `PriceGroupsCard`, `ManageCard`
- query keys: `['price-groups', tid]`, `['rules', tid]`, `['templates']`, `['tournament', tid]`, `['tournaments']`
- endpoints: `/api/v1/tournaments/{…}`, `/api/v1/tournaments/{…}/${archived ? `, `/api/v1/tournaments/{…}/price-groups`, `/api/v1/tournaments/{…}/price-groups/{…}`, `/api/v1/tournaments/{…}/save-as-template`

### `features/setup/SetupPage.tsx`
- exports: `SetupPage`
- query keys: `['access', tid]`, `['progress', tid]`, `['rules', tid]`, `['teams', tid]`, `['tournament', tid]`, `['tournaments']`
- endpoints: `/api/v1/tournaments/{…}`, `/api/v1/tournaments/{…}/access`, `/api/v1/tournaments/{…}/progress`, `/api/v1/tournaments/{…}/rules`, `/api/v1/tournaments/{…}/rules${confirmTeamRemoval ? `, `/api/v1/tournaments/{…}/rules/preview`

### `features/setup/rulesSchema.ts`
- exports: `RuleKey`, `FieldDef`, `Section`, `getRuleValue`, `SECTIONS`

### `features/standings/LeaderboardsPage.tsx`
S32: organizer leaderboards (Most runs, Most wickets, MVP).
- exports: `LeaderboardsPage`
- query keys: `['leaderboards', tid]`
- endpoints: `/api/v1/tournaments/{…}/leaderboards`

### `features/standings/LeaderboardsPanel.tsx`
- exports: `LeaderboardsPanel`

### `features/standings/PublicLeaderboardsPage.tsx`
S36: public viewer leaderboards (`/v/{code}/leaderboards`).
- exports: `PublicLeaderboardsPage`
- query keys: `['public-leaderboards', code]`
- endpoints: `/api/v1/viewer/${encodeURIComponent(code ?? `

### `features/standings/PublicStandingsPage.tsx`
S35: public viewer standings and qualification outlook (`/v/{code}/standings`).
- exports: `PublicStandingsPage`
- query keys: `['public-outlook', code]`, `['public-standings-detail', code]`
- endpoints: `/api/v1/viewer/{…}/outlook`, `/api/v1/viewer/{…}/standings/detail`

### `features/standings/StandingsPage.tsx`
S31: organizer standings, per-match NRR detail, recorded random draw, and qualification outlook.
- exports: `StandingsPage`
- query keys: `['fixtures', tid]`, `['outlook', tid]`, `['standings-detail', tid]`
- endpoints: `/api/v1/tournaments/{…}/outlook`, `/api/v1/tournaments/{…}/standings/detail`, `/api/v1/tournaments/{…}/standings/draw`

### `features/standings/StandingsPanel.tsx`
- exports: `StandingsAndOutlookPanel`

### `features/teams/TeamsPage.tsx`
- exports: `TeamsPage`
- query keys: `['teams', tid]`, `['tournaments']`
- endpoints: `/api/v1/tournaments/{…}/teams`, `/api/v1/tournaments/{…}/teams/{…}`, `/api/v1/tournaments/{…}/teams/{…}/logo`

### `features/tournaments/TemplatesPage.tsx`
- exports: `TemplatesPage`
- query keys: `['templates']`
- endpoints: `/api/v1/templates`, `/api/v1/templates/{…}`

### `features/tournaments/TournamentLayout.tsx`
Header with the tournament switcher (S5) and section tabs. The URL carries the current tournament.
- exports: `TournamentLayout`
- query keys: `['access', tid]`, `['tournament', tid]`, `['tournaments']`
- endpoints: `/api/v1/tournaments`, `/api/v1/tournaments/{…}`, `/api/v1/tournaments/{…}/access`

### `features/tournaments/TournamentsPage.tsx`
- exports: `TournamentsPage`
- query keys: `['templates']`, `['tournaments', archived]`, `['tournaments']`
- endpoints: `/api/v1/templates`, `/api/v1/tournaments`, `/api/v1/tournaments?status=${archived ? `

### `features/viewer/PublicSquadsPage.tsx`
Public squads view (`/v/{code}/squads`) — mobile-first, low-scroll stadium broadcast roster.
- exports: `PublicSquadsPage`
- query keys: `['public-squads', code]`
- endpoints: `/api/v1/viewer/{…}/squads`

### `features/viewer/ViewerEntryPage.tsx`
- exports: `ViewerEntryPage`
- endpoints: `/api/v1/viewer/resolve`

### `features/viewer/ViewerLayout.tsx`
S34: unified viewer portal shell (`/v/{code}/*`) with live SSE status indicator, section tabs, and mobile bottom dock.
- exports: `ViewerLayout`
- query keys: `['viewer', code]`
- endpoints: `/api/v1/viewer/{…}`

### `features/viewer/ViewerOverviewPage.tsx`
- exports: `ViewerOverviewPage`
- query keys: `['public-fixtures', code]`, `['viewer', code]`
- endpoints: `/api/v1/viewer/{…}`, `/api/v1/viewer/{…}/fixtures`

### `features/viewer/useTournamentStream.ts`
C-55 / E-46: subscribes to the public SSE stream for {@code code}, invalidates affected TanStack Query caches on every committed event, and surfaces connection state ("Reconnecting...") if the stream drops.
- exports: `StreamStatus`, `useTournamentStream`
- query keys: `['access', tournamentId]`, `['applicants', tournamentId]`, `['auction', tournamentId]`, `['deliveries']`, `['fixtures', tournamentId]`, `['leaderboards', tournamentId]`, `['outlook', tournamentId]`, `['pool', tournamentId]`, `['progress', tournamentId]`, `['public-auction', code]`, `['public-deliveries', base]`, `['public-fixtures', code]`, `['public-leaderboards', code]`, `['public-outlook', code]`, `['public-scoring', base]`, `['public-squads', code]`, `['public-standings', code]`, `['public-standings-detail', code]`, `['scorer-fixtures']`, `['scorer-me']`, `['scoring']`, `['squads', tournamentId]`, `['standings-detail', tournamentId]`, `['tournament', tournamentId]`, `['viewer', code]`
- endpoints: `/api/v1/viewer/{…}/matches/{…}/scoring`, `/api/v1/viewer/{…}/stream`

### `main.tsx`

### `shared/labels.ts`
Shared domain labels used across multiple features.
- exports: `ROLE_LABEL`, `FORMAT_LABEL`

### `shared/useAction.ts`
Shared state/error wrapper for imperative API mutations (with optimistic-concurrency `If-Match` / `Idempotency-Key` headers handled by the caller via `api()`).
- exports: `useAction`

### `vite-env.d.ts`

## Design tokens (`styles.css` header)

```css
/* ==========================================================================
   BoliBazz — "Futuristic Sports Broadcast" Design System
   ========================================================================== */

:root {
  --bg: #040711;
  --card: rgba(12, 18, 32, 0.76);
  --card-2: rgba(19, 28, 49, 0.84);
  --card-elevated: rgba(24, 35, 60, 0.88);
  --glass-blur: blur(16px);
  --ink: #f8fafc;
  --muted: #94a3b8;
  --line: rgba(148, 163, 184, 0.16);
  --line-strong: rgba(56, 189, 248, 0.28);

  --green: #16a34a;
  --green-2: #22c55e;
  --emerald: #10b981;
  --cyan: #22d3ee;
  --cyan-bg: rgba(34, 211, 238, 0.12);
  --green-bg: rgba(16, 185, 129, 0.14);

  --red: #ef4444;
  --red-bg: rgba(239, 68, 68, 0.14);

  --amber: #f59e0b;
  --gold: #fbbf24;
  --amber-bg: rgba(245, 158, 11, 0.14);

  --ring: #22d3ee;
  --glow: rgba(16, 185, 129, 0.32);
  --glow-cyan: rgba(34, 211, 238, 0.24);
  --glow-gold: rgba(251, 191, 36, 0.28);
  --on-accent: #04101f;

  --font-sans: 'Inter', system-ui, -apple-system, 'Segoe UI', Roboto, sans-serif;
  --font-display: 'Barlow Condensed', 'Inter', system-ui, sans-serif;
  --font-mono: 'JetBrains Mono', ui-monospace, Menlo, Consolas, monospace;

  font-family: var(--font-sans);
  color: var(--ink);
  background: var(--bg);
  line-height: 1.5;
  -webkit-font-smoothing: antialiased;
  color-scheme: dark;
}
```

CSS class vocabulary used across screens: alert, auction-banner, badge, ball-chip, ball-strip, bid-amount, bid-team, brand-crest, brand-mark, brand-wordmark, broadcast-ticker, broadcast-ticker-tag, btn-row, button, card, card-elevated, card-header, code, data-table, dialog-backdrop, divider, empty-state, eyebrow, field, flex-1, grid2, hero-banner, impact, kpi-value, leader-line, live-dot, lot-name, lot-photo, lot-stage, mobile-dock, mono, muted, narrow, next-bid, page, page-header, purse-card, purse-strip, role-pill, row, sold-confirm, spread, sr-only, stat-card, stat-grid, status-pill, stepper, table-scroll, tabs, tap-grid, tap-team, tap-tile, teamlist, tick, topbar
