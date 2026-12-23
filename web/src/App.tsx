import { lazy, Suspense, type ReactNode } from 'react';
import { Navigate, Route, Routes, useLocation } from 'react-router-dom';
import { useMe } from './features/auth/useMe';

const lazyNamed = <T extends Record<string, React.ComponentType<any>>, K extends keyof T>(
  loader: () => Promise<T>,
  name: K,
) => lazy(() => loader().then((m) => ({ default: m[name] })));

const LoginPage = lazyNamed(() => import('./features/auth/LoginPage'), 'LoginPage');
const ChangePasswordPage = lazyNamed(() => import('./features/auth/ChangePasswordPage'), 'ChangePasswordPage');
const TournamentsPage = lazyNamed(() => import('./features/tournaments/TournamentsPage'), 'TournamentsPage');
const TournamentLayout = lazyNamed(() => import('./features/tournaments/TournamentLayout'), 'TournamentLayout');
const TemplatesPage = lazyNamed(() => import('./features/tournaments/TemplatesPage'), 'TemplatesPage');
const AdminPage = lazyNamed(() => import('./features/admin/AdminPage'), 'AdminPage');
const SetupPage = lazyNamed(() => import('./features/setup/SetupPage'), 'SetupPage');
const TeamsPage = lazyNamed(() => import('./features/teams/TeamsPage'), 'TeamsPage');
const AccessPage = lazyNamed(() => import('./features/access/AccessPage'), 'AccessPage');
const ApplicantsPage = lazyNamed(() => import('./features/applicants/ApplicantsPage'), 'ApplicantsPage');
const RegistrationFormPage = lazyNamed(() => import('./features/applicants/RegistrationFormPage'), 'RegistrationFormPage');
const ScorerHomePage = lazyNamed(() => import('./features/scoring/ScorerHomePage'), 'ScorerHomePage');
const AuctionControlPage = lazyNamed(() => import('./features/auction/AuctionControlPage'), 'AuctionControlPage');
const AuctionHistoryPage = lazyNamed(() => import('./features/auction/AuctionHistoryPage'), 'AuctionHistoryPage');
const SquadsPage = lazyNamed(() => import('./features/auction/SquadsPage'), 'SquadsPage');
const ViewerAuctionPage = lazyNamed(() => import('./features/auction/ViewerAuctionPage'), 'ViewerAuctionPage');
const BigScreenPage = lazyNamed(() => import('./features/auction/BigScreenPage'), 'BigScreenPage');
const FixturesPage = lazyNamed(() => import('./features/fixtures/FixturesPage'), 'FixturesPage');
const LineupPickerPage = lazyNamed(() => import('./features/fixtures/LineupPickerPage'), 'LineupPickerPage');
const PublicFixturesPage = lazyNamed(() => import('./features/fixtures/PublicFixturesPage'), 'PublicFixturesPage');
const LiveScoringPage = lazyNamed(() => import('./features/scoring/LiveScoringPage'), 'LiveScoringPage');
const CorrectionReviewPage = lazyNamed(() => import('./features/scoring/CorrectionReviewPage'), 'CorrectionReviewPage');
const PublicScorecardPage = lazyNamed(() => import('./features/scoring/PublicScorecardPage'), 'PublicScorecardPage');
const StandingsPage = lazyNamed(() => import('./features/standings/StandingsPage'), 'StandingsPage');
const PublicStandingsPage = lazyNamed(() => import('./features/standings/PublicStandingsPage'), 'PublicStandingsPage');
const LeaderboardsPage = lazyNamed(() => import('./features/standings/LeaderboardsPage'), 'LeaderboardsPage');
const PublicLeaderboardsPage = lazyNamed(() => import('./features/standings/PublicLeaderboardsPage'), 'PublicLeaderboardsPage');
const ExportsPage = lazyNamed(() => import('./features/exports/ExportsPage'), 'ExportsPage');
const PublicExportsPage = lazyNamed(() => import('./features/exports/PublicExportsPage'), 'PublicExportsPage');
const ViewerLayout = lazyNamed(() => import('./features/viewer/ViewerLayout'), 'ViewerLayout');
const ViewerEntryPage = lazyNamed(() => import('./features/viewer/ViewerEntryPage'), 'ViewerEntryPage');
const ViewerOverviewPage = lazyNamed(() => import('./features/viewer/ViewerOverviewPage'), 'ViewerOverviewPage');
const PublicSquadsPage = lazyNamed(() => import('./features/viewer/PublicSquadsPage'), 'PublicSquadsPage');
const ChampionsWallPreviewPage = lazyNamed(() => import('./features/fixtures/ChampionsWallPreviewPage'), 'ChampionsWallPreviewPage');

/** Organizer screens: signed in, password already changed. */
function RequireOrganizer({ children }: { children: ReactNode }) {
  const me = useMe();
  const location = useLocation();
  if (me.isLoading) return <p className="page muted">Loading…</p>;
  if (!me.data) return <Navigate to="/login" replace state={{ from: location.pathname }} />;
  if (me.data.mustChangePassword) return <Navigate to="/change-password" replace />;
  if (me.data.roles.includes('SCORER')) return <Navigate to="/scorer" replace />;
  return <>{children}</>;
}

export function App() {
  return (
    <>
      <a className="skip-link" href="#main-content">Skip to main content</a>
      <div id="main-content" tabIndex={-1}>
        <Suspense fallback={<p className="page muted">Loading…</p>}>
          <Routes>
            <Route path="/login" element={<LoginPage />} />
            <Route path="/change-password" element={<ChangePasswordPage />} />
            <Route path="/v" element={<ViewerEntryPage />} />
            <Route path="/preview/champions-wall" element={<ChampionsWallPreviewPage />} />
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
            </Route>
            <Route path="/r/:token" element={<RegistrationFormPage />} />
            <Route path="/" element={<RequireOrganizer><TournamentsPage /></RequireOrganizer>} />
            <Route path="/admin" element={<RequireOrganizer><AdminPage /></RequireOrganizer>} />
            <Route path="/templates" element={<RequireOrganizer><TemplatesPage /></RequireOrganizer>} />
            <Route path="/scorer" element={<ScorerHomePage />} />
            <Route path="/scorer/fixtures/:matchId/lineup/:teamId" element={<LineupPickerPage scope="scorer" />} />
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
            </Route>
            <Route path="*" element={<main className="page"><h1>Page not found</h1><a href="/">Go home</a></main>} />
          </Routes>
        </Suspense>
      </div>
    </>
  );
}
