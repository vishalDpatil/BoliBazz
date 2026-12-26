import { cleanup, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { Route, Routes } from 'react-router-dom';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { renderWithProviders } from '../../test/testUtils';
import { LeaderboardsPage } from './LeaderboardsPage';
import { PublicLeaderboardsPage } from './PublicLeaderboardsPage';
import { PublicStandingsPage } from './PublicStandingsPage';
import { StandingsPage } from './StandingsPage';

describe('standings & leaderboards', () => {
  const fetchMock = vi.fn();

  beforeEach(() => {
    fetchMock.mockReset();
    vi.stubGlobal('fetch', fetchMock);
    document.cookie = 'XSRF-TOKEN=t1; path=/';
  });

  afterEach(() => {
    vi.unstubAllGlobals();
    vi.restoreAllMocks();
  });

  const standingsDetail = {
    hasUnresolvedCutoffTie: true,
    rows: [
      {
        teamId: 'tm1', teamName: 'Kings', played: 2, won: 2, lost: 0, tied: 0, noResult: 0,
        points: 4, nrr: 1.25, runsScored: 150, oversFaced: '10.0', runsConceded: 125, oversBowled: '10.0',
        qualified: true, eliminated: false, nrrDetails: [
          { matchId: 'm1', opponentName: 'Titans', outcomeCode: 'W', excludedFromNrr: false, runsScored: 80, ballsFaced: 30, allOutQuotaApplied: true, runsConceded: 60, ballsBowled: 30 },
        ],
      },
      {
        teamId: 'tm2', teamName: 'Titans', played: 2, won: 0, lost: 2, tied: 0, noResult: 0,
        points: 0, nrr: -1.25, runsScored: 125, oversFaced: '10.0', runsConceded: 150, oversBowled: '10.0',
        qualified: false, eliminated: true, nrrDetails: [],
      },
    ],
    unresolvedTiedGroups: [
      { tiedGroupKey: 'grp1', teamIds: ['tm1', 'tm2'], teamNames: ['Kings', 'Titans'] },
    ],
    recordedDraws: [{ tiedGroupKey: 'grp0', reason: 'Coin toss', orderedTeamNames: ['Kings', 'Titans'] }],
  };

  const outlookData = {
    active: true,
    cutoff: 2,
    officialMatches: 1,
    totalMatches: 2,
    teams: [
      { teamId: 'tm1', teamName: 'Kings', currentPoints: 4, maxPossiblePoints: 4, status: 'QUALIFIED', statusLabel: 'Qualified', summary: 'Top 2 assured', nrrMarginHint: { referenceScore: 60, minWinMarginRuns: 10, chaseWithinOvers: '4.2' } },
      { teamId: 'tm2', teamName: 'Titans', currentPoints: 0, maxPossiblePoints: 2, status: 'ELIMINATED', statusLabel: 'Eliminated', summary: 'Cannot catch up', nrrMarginHint: null },
    ],
  };

  const leaderboardsData = {
    mostRuns: [
      {
        squadMemberId: 'p1', rank: 1, playerName: 'Virat', teamName: 'Kings', matches: 2, runs: 120, ballsFaced: 60, strikeRate: 200.0,
        matchLines: [{ matchId: 'm1', opponentName: 'Titans', runs: 70, ballsFaced: 35, wickets: 0, legalBalls: 0, mvpPoints: 90 }],
      },
    ],
    mostWickets: [
      {
        squadMemberId: 'p2', rank: 1, playerName: 'Bumrah', teamName: 'Titans', matches: 2, wickets: 5, legalBalls: 24, economy: 4.5,
        matchLines: [{ matchId: 'm1', opponentName: 'Kings', runs: 0, ballsFaced: 0, wickets: 3, legalBalls: 12, mvpPoints: 80 }],
      },
    ],
    mvp: [
      {
        squadMemberId: 'p1', rank: 1, playerName: 'Virat', teamName: 'Kings', matches: 2, runs: 120, wickets: 1, dots: 10, mvpPoints: 150,
        matchLines: [],
      },
    ],
  };

  it('StandingsPage renders standings, outlook, and records random draw', async () => {
    fetchMock.mockImplementation(async (url: string, init?: RequestInit) => {
      if (url === '/api/v1/tournaments/t1/rules') return new Response(JSON.stringify({ rules: { format: 'LEAGUE_PLAYOFFS' } }), { status: 200 });
      if (url === '/api/v1/tournaments/t1/standings/detail') return new Response(JSON.stringify(standingsDetail), { status: 200 });
      if (url === '/api/v1/tournaments/t1/outlook') return new Response(JSON.stringify(outlookData), { status: 200 });
      if (url === '/api/v1/tournaments/t1/teams') return new Response(JSON.stringify([]), { status: 200 });
      if (url === '/api/v1/tournaments/t1/standings/draw' && init?.method === 'POST') return new Response(null, { status: 204 });
      return new Response('{}', { status: 200 });
    });

    renderWithProviders(
      <Routes>
        <Route path="/t/:tid/standings" element={<StandingsPage />} />
      </Routes>,
      { route: '/t/t1/standings' },
    );

    expect(await screen.findAllByText('Kings')).not.toHaveLength(0);
    expect(screen.getByText('Record random draw')).toBeInTheDocument();

    await userEvent.type(screen.getByLabelText(/Reason/i), 'Coin toss');
    await userEvent.click(screen.getAllByRole('button', { name: 'Down' })[0]);
    await userEvent.click(screen.getAllByRole('button', { name: 'Up' })[1]);
    await userEvent.click(screen.getByRole('button', { name: 'Save draw result' }));
    await waitFor(() => expect(fetchMock).toHaveBeenCalledWith('/api/v1/tournaments/t1/standings/draw', expect.anything()));

    // Expand NRR details for Kings
    await userEvent.click(screen.getAllByRole('button', { name: /Kings/i })[0]);
    expect((await screen.findAllByText(/Titans/)).length).toBeGreaterThan(0);
  });

  it('StandingsPage renders knockout bracket when format is KNOCKOUT', async () => {
    fetchMock.mockImplementation(async (url: string) => {
      if (url === '/api/v1/tournaments/t1/rules') return new Response(JSON.stringify({ rules: { format: 'KNOCKOUT' } }), { status: 200 });
      if (url === '/api/v1/tournaments/t1/fixtures') {
        return new Response(JSON.stringify([
          { id: 'm1', stage: 'KNOCKOUT', round: 1, slotLabel: 'Final', homeTeam: { teamId: 'tm1', name: 'Kings' }, awayTeam: { teamId: 'tm2', name: 'Titans' }, status: 'OFFICIAL', winnerTeam: { teamId: 'tm1', name: 'Kings' } },
        ]), { status: 200 });
      }
      if (url === '/api/v1/tournaments/t1/teams') return new Response(JSON.stringify([]), { status: 200 });
      return new Response('{}', { status: 200 });
    });

    renderWithProviders(
      <Routes>
        <Route path="/t/:tid/standings" element={<StandingsPage />} />
      </Routes>,
      { route: '/t/t1/standings' },
    );
    expect(await screen.findByText('Knockout Bracket')).toBeInTheDocument();
  });

  it('PublicStandingsPage, LeaderboardsPage, and PublicLeaderboardsPage render', async () => {
    fetchMock.mockImplementation(async (url: string) => {
      if (url.includes('/standings/detail')) return new Response(JSON.stringify({ ...standingsDetail, unresolvedTiedGroups: [] }), { status: 200 });
      if (url.includes('/outlook')) return new Response(JSON.stringify(outlookData), { status: 200 });
      if (url.includes('/leaderboards')) return new Response(JSON.stringify(leaderboardsData), { status: 200 });
      if (url.endsWith('/viewer/CODE')) return new Response(JSON.stringify({ format: 'LEAGUE' }), { status: 200 });
      return new Response('{}', { status: 200 });
    });

    renderWithProviders(
      <Routes>
        <Route path="/v/:code/standings" element={<PublicStandingsPage />} />
      </Routes>,
      { route: '/v/CODE/standings' },
    );
    expect((await screen.findAllByText('Kings')).length).toBeGreaterThan(0);
    cleanup();

    renderWithProviders(
      <Routes>
        <Route path="/t/:tid/leaderboards" element={<LeaderboardsPage />} />
      </Routes>,
      { route: '/t/t1/leaderboards' },
    );
    expect((await screen.findAllByText('Virat')).length).toBeGreaterThan(0);
    cleanup();

    renderWithProviders(
      <Routes>
        <Route path="/v/:code/leaderboards" element={<PublicLeaderboardsPage />} />
      </Routes>,
      { route: '/v/CODE/leaderboards' },
    );
    await userEvent.click(await screen.findByRole('button', { name: 'Most wickets' }));
    expect((await screen.findAllByText('Bumrah')).length).toBeGreaterThan(0);
    await userEvent.click(screen.getByRole('button', { name: 'MVP' }));
    expect((await screen.findAllByText('Virat')).length).toBeGreaterThan(0);
    await userEvent.click(screen.getByRole('button', { name: 'Most runs' }));
    await userEvent.click(screen.getByRole('button', { name: /Virat/i }));
    expect(await screen.findByText('Virat (Kings)')).toBeInTheDocument();
    await userEvent.click(screen.getByRole('button', { name: 'Close' }));
  });

  it('PublicStandingsPage handles KNOCKOUT and error states', async () => {
    fetchMock.mockImplementation(async (url: string) => {
      if (url.endsWith('/viewer/KO')) return new Response(JSON.stringify({ format: 'KNOCKOUT' }), { status: 200 });
      if (url.includes('/fixtures')) return new Response(JSON.stringify({ matches: [] }), { status: 200 });
      return new Response(JSON.stringify({ detail: 'Failed' }), { status: 500 });
    });

    renderWithProviders(
      <Routes>
        <Route path="/v/:code/standings" element={<PublicStandingsPage />} />
      </Routes>,
      { route: '/v/KO/standings' },
    );
    expect(await screen.findByText('Knockout Bracket')).toBeInTheDocument();
    cleanup();

    fetchMock.mockImplementation(async () => new Response(JSON.stringify({ detail: 'Standings unavailable' }), { status: 500 }));
    renderWithProviders(
      <Routes>
        <Route path="/v/:code/standings" element={<PublicStandingsPage />} />
      </Routes>,
      { route: '/v/ERR/standings' },
    );
    expect(await screen.findByRole('alert')).toHaveTextContent('Standings unavailable');
    cleanup();

    // StandingsPanel empty rows + hasUnresolvedCutoffTie + soWins/woWins/tiedGroupKey
    const { StandingsAndOutlookPanel } = await import('./StandingsPanel');
    renderWithProviders(
      <StandingsAndOutlookPanel
        standings={{ rows: [], unresolvedTiedGroups: [], recordedDraws: [], hasUnresolvedCutoffTie: true } as any}
      />,
    );
    expect(screen.getByText('No teams configured yet.')).toBeInTheDocument();
    cleanup();

    renderWithProviders(
      <StandingsAndOutlookPanel
        standings={{
          rows: [{ teamId: 'tm1', teamName: 'Kings', rank: 1, played: 2, won: 2, lost: 0, tied: 0, noResult: 0, points: 4, nrr: 1.0, soWins: 1, soLosses: 0, woWins: 1, woLosses: 0, tiedGroupKey: 'tg1', drawApplied: false, nrrDetails: [] }],
          unresolvedTiedGroups: [],
          recordedDraws: [],
          hasUnresolvedCutoffTie: false,
        } as any}
        outlook={{ active: true, cutoff: 2, teams: [] } as any}
      />,
    );
    expect(screen.getByText(/1W\/0L \(SO\)/)).toBeInTheDocument();
  });

  it('PublicLeaderboardsPage renders API error state', async () => {
    fetchMock.mockImplementation(async () => new Response(JSON.stringify({ detail: 'Leaderboards unavailable' }), { status: 500 }));
    renderWithProviders(
      <Routes>
        <Route path="/v/:code/leaderboards" element={<PublicLeaderboardsPage />} />
      </Routes>,
      { route: '/v/ERR/leaderboards' },
    );
    expect(await screen.findByRole('alert')).toHaveTextContent('Leaderboards unavailable');
  });
});
