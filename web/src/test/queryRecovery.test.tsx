import { screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { Route, Routes } from 'react-router-dom';
import { afterEach, expect, it, vi } from 'vitest';
import { AccessPage } from '../features/access/AccessPage';
import { ApplicantsPage } from '../features/applicants/ApplicantsPage';
import { AuctionControlPage } from '../features/auction/AuctionControlPage';
import { SquadsPage } from '../features/auction/SquadsPage';
import { ExportsPage } from '../features/exports/ExportsPage';
import { FixturesPage } from '../features/fixtures/FixturesPage';
import { CorrectionReviewPage } from '../features/scoring/CorrectionReviewPage';
import { LiveScoringPage } from '../features/scoring/LiveScoringPage';
import { PublicScorecardPage } from '../features/scoring/PublicScorecardPage';
import { SetupPage } from '../features/setup/SetupPage';
import { LeaderboardsPage } from '../features/standings/LeaderboardsPage';
import { StandingsPage } from '../features/standings/StandingsPage';
import { TeamsPage } from '../features/teams/TeamsPage';
import { PublicSquadsPage } from '../features/viewer/PublicSquadsPage';
import { renderWithProviders } from './testUtils';

afterEach(() => vi.unstubAllGlobals());

const tournament = '/api/v1/tournaments/t1';
const viewer = '/api/v1/viewer/PUBLIC';
const scorer = '/api/v1/scorer/matches/m1/scoring';
const routeCases = [
  ['access', '/t/:tid/access', '/t/t1/access', `${tournament}/access`, <AccessPage />],
  ['applicants', '/t/:tid/applicants', '/t/t1/applicants', `${tournament}/applicants`, <ApplicantsPage />],
  ['applicant pool', '/t/:tid/applicants', '/t/t1/applicants', `${tournament}/applicants/pool`, <ApplicantsPage />],
  ['auction', '/t/:tid/auction', '/t/t1/auction', `${tournament}/auction`, <AuctionControlPage />],
  ['fixtures', '/t/:tid/fixtures', '/t/t1/fixtures', `${tournament}/fixtures`, <FixturesPage />],
  ['leaderboards', '/t/:tid/leaderboards', '/t/t1/leaderboards', `${tournament}/leaderboards`, <LeaderboardsPage />],
  ['organizer squads', '/t/:tid/squads', '/t/t1/squads', `${tournament}/squads`, <SquadsPage />],
  ['score correction review', '/t/:tid/matches/:matchId/corrections', '/t/t1/matches/m1/corrections', `${tournament}/matches/m1/scoring`, <CorrectionReviewPage />],
  ['score entry', '/scorer/matches/:matchId/scoring', '/scorer/matches/m1/scoring', scorer, <LiveScoringPage scope="scorer" />],
  ['settings', '/t/:tid/setup', '/t/t1/setup', `${tournament}/rules`, <SetupPage />],
  ['standings', '/t/:tid/standings', '/t/t1/standings', `${tournament}/standings/detail`, <StandingsPage />],
  ['standings rules', '/t/:tid/standings', '/t/t1/standings', `${tournament}/rules`, <StandingsPage />],
  ['knockout bracket', '/t/:tid/standings', '/t/t1/standings', `${tournament}/fixtures`, <StandingsPage />],
  ['team directory', '/t/:tid/teams', '/t/t1/teams', `${tournament}/teams`, <TeamsPage />],
  ['viewer scorecard', '/v/:code/matches/:matchId', '/v/PUBLIC/matches/m1', `${viewer}/matches/m1/scoring`, <PublicScorecardPage />],
  ['viewer squads', '/v/:code/squads', '/v/PUBLIC/squads', `${viewer}/squads`, <PublicSquadsPage />],
] as const;

it.each(routeCases)('%s reports a failed request and retries the same resource', async (name, path, route, failedUrl, page) => {
  const problem = 'Tournament data is temporarily unavailable.';
  const fetchResource = vi.fn(async (url: string) => {
    if (url === failedUrl) return Response.json({ detail: problem }, { status: 503 });
    if (url.endsWith('/rules')) return Response.json({ rules: { format: name === 'knockout bracket' ? 'KNOCKOUT' : 'LEAGUE' } });
    return Response.json([]);
  });
  vi.stubGlobal('fetch', fetchResource);

  renderWithProviders(<Routes><Route path={path} element={page} /></Routes>, { route });

  expect(await screen.findByRole('alert')).toHaveTextContent(problem);
  await userEvent.click(screen.getByRole('button', { name: 'Retry' }));
  await waitFor(() => expect(fetchResource.mock.calls.filter(([url]) => url === failedUrl)).toHaveLength(2));
});

it('keeps tournament downloads available while recovering the organizer share-card list', async () => {
  const fetchResource = vi.fn()
    .mockRejectedValueOnce(new TypeError('Network unavailable'))
    .mockResolvedValueOnce(Response.json([]));
  vi.stubGlobal('fetch', fetchResource);

  renderWithProviders(<Routes><Route path="/t/:tid/exports" element={<ExportsPage />} /></Routes>, {
    route: '/t/t1/exports',
  });

  expect(await screen.findByRole('alert')).toHaveTextContent('Could not load squads.');
  expect(screen.getByRole('link', { name: 'Download squads PDF' }))
    .toHaveAttribute('href', `${tournament}/exports/squads.pdf`);
  await userEvent.click(screen.getByRole('button', { name: 'Retry' }));
  expect(await screen.findByText('No teams available yet.')).toBeVisible();
  expect(screen.queryByRole('alert')).not.toBeInTheDocument();
});
