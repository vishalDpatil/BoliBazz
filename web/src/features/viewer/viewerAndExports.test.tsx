import { act, cleanup, fireEvent, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { Route, Routes } from 'react-router-dom';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { renderWithProviders } from '../../test/testUtils';
import { ExportsPage } from '../exports/ExportsPage';
import { PublicExportsPage } from '../exports/PublicExportsPage';
import { PublicSquadsPage } from './PublicSquadsPage';
import { useTournamentStream } from './useTournamentStream';
import { ViewerEntryPage } from './ViewerEntryPage';
import { ViewerLayout } from './ViewerLayout';
import { ViewerOverviewPage } from './ViewerOverviewPage';

const navigateMock = vi.fn();
vi.mock('react-router-dom', async () => {
  const actual = await vi.importActual<typeof import('react-router-dom')>('react-router-dom');
  return { ...actual, useNavigate: () => navigateMock };
});

describe('viewer & exports', () => {
  const fetchMock = vi.fn();

  beforeEach(() => {
    navigateMock.mockReset();
    fetchMock.mockReset();
    vi.stubGlobal('fetch', fetchMock);
    document.cookie = 'XSRF-TOKEN=t1; path=/';
  });

  afterEach(() => {
    vi.unstubAllGlobals();
    vi.restoreAllMocks();
  });

  it('ViewerEntryPage resolves viewer code and handles invalid code', async () => {
    fetchMock
      .mockResolvedValueOnce(new Response(JSON.stringify({ detail: 'Invalid code' }), { status: 404 }))
      .mockResolvedValueOnce(new Response(JSON.stringify({ code: 'ABCD1234' }), { status: 200 }));

    renderWithProviders(<ViewerEntryPage />);
    await userEvent.type(screen.getByLabelText('Viewer code'), 'BAD1');
    await userEvent.click(screen.getByRole('button', { name: 'Watch' }));
    expect(await screen.findByRole('alert')).toHaveTextContent('Invalid code');

    await userEvent.clear(screen.getByLabelText('Viewer code'));
    await userEvent.type(screen.getByLabelText('Viewer code'), 'abcd-1234');
    await userEvent.click(screen.getByRole('button', { name: 'Watch' }));
    await waitFor(() => expect(navigateMock).toHaveBeenCalledWith('/v/ABCD1234'));
  });

  it('ViewerLayout + ViewerOverviewPage + PublicSquadsPage + PublicExportsPage + ExportsPage render', async () => {
    const squads = [
      {
        teamId: 'tm1', teamName: 'Kings', pointsStart: 10000, topups: 0, spent: 1500, refunded: 0, pointsLeft: 8500,
        teamCardPath: '/api/v1/viewer/CODE/exports/cards/teams/tm1.png',
        members: [{ memberId: 'm1', name: 'Virat', role: 'BATSMAN', price: 1500, acquiredVia: 'AUCTION', status: 'ACTIVE', shareCardPath: '/card.png' }],
      },
    ];
    fetchMock.mockImplementation(async (url: string) => {
      if (url === '/api/v1/viewer/CODE') {
        return new Response(JSON.stringify({
          tournamentName: 'Diwali Cup',
          format: 'LEAGUE_PLAYOFFS',
          stage: 'LEAGUE',
          status: 'ACTIVE',
          oversPerSide: 10,
          playingSide: 6,
          purse: 10000,
          squadSize: 8,
          teamCount: 6,
          asOf: '2026-12-20T10:00:00Z',
          teams: [{ name: 'Kings', shortCode: 'KIN', logoUrl: null }, { name: 'Titans', shortCode: 'TIT', logoUrl: '/t.png' }],
          impact: { totalMatches: 15, requiredPool: 48, auctionPoints: 60000 },
        }), { status: 200 });
      }
      if (url.includes('/squads')) return new Response(JSON.stringify(squads), { status: 200 });
      if (url.includes('/fixtures')) {
        return new Response(JSON.stringify({
          matches: [
            { id: 'm1', stage: 'LEAGUE', status: 'LIVE', homeTeam: { name: 'Kings' }, awayTeam: { name: 'Titans' }, date: '2026-12-20', time: '10:00', court: 'C1' },
            { id: 'm2', stage: 'LEAGUE', status: 'SCHEDULED', homeTeam: { name: 'Kings' }, awayTeam: { name: 'Titans' }, date: '2026-12-21', time: '11:00', court: 'C1' },
            { id: 'm3', stage: 'PLAYOFF', slotLabel: 'Final', status: 'OFFICIAL', homeTeam: { name: 'Kings' }, awayTeam: { name: 'Titans' }, winnerTeam: { name: 'Kings' } },
          ],
        }), { status: 200 });
      }
      if (url.includes('/standings')) {
        return new Response(JSON.stringify({
          rows: [{ teamId: 'tm1', teamName: 'Kings', played: 1, won: 1, lost: 0, tied: 0, noResult: 0, points: 2, nrr: 1.5, nrrDetails: [] }],
          unresolvedTiedGroups: [],
          recordedDraws: [],
        }), { status: 200 });
      }
      if (url.includes('/leaderboards')) {
        return new Response(JSON.stringify({
          mostRuns: [{ squadMemberId: 'p1', rank: 1, playerName: 'Virat', teamName: 'Kings', matches: 1, runs: 80, ballsFaced: 40, strikeRate: 200, matchLines: [] }],
          mostWickets: [],
          mvp: [],
        }), { status: 200 });
      }
      if (url.includes('/matches/m1/scoring')) {
        return new Response(JSON.stringify({
          status: 'LIVE',
          currentInnings: '2',
          battingTeamName: 'Kings',
          oversLimit: 10,
          target: 80,
          score: { runs: 45, wickets: 2, legalBalls: 18 },
          freeHitPending: true,
          lastSixBalls: ['1', '4', 'W', 'WD', '0', 'NB'],
          strikerName: 'Virat',
          nonStrikerName: 'Rohit',
          bowlerName: 'Bumrah',
        }), { status: 200 });
      }
      if (url.includes('/auction')) {
        return new Response(JSON.stringify({
          status: 'RUNNING',
          round: 1,
          lot: { name: 'Hardik', priceGroup: 'Marquee', openingPrice: 500, highestBid: { amount: 900, teamName: 'Kings' } },
          teams: [],
        }), { status: 200 });
      }
      return new Response('{}', { status: 200 });
    });

    renderWithProviders(
      <Routes>
        <Route path="/v/:code" element={<ViewerLayout />}>
          <Route index element={<ViewerOverviewPage />} />
          <Route path="squads" element={<PublicSquadsPage />} />
          <Route path="exports" element={<PublicExportsPage />} />
        </Route>
      </Routes>,
      { route: '/v/CODE' },
    );

    expect((await screen.findAllByText('Diwali Cup')).length).toBeGreaterThan(0);
    expect(await screen.findByText('Hardik')).toBeInTheDocument();
    expect(await screen.findByText('45/2')).toBeInTheDocument();
    expect(screen.getByText('Free hit')).toBeInTheDocument();
    vi.stubGlobal('navigator', { clipboard: { writeText: vi.fn().mockResolvedValue(undefined) } });
    const copyBtns = screen.getAllByRole('button', { name: 'Copy live link' });
    for (const btn of copyBtns) await userEvent.click(btn);
    cleanup();

    renderWithProviders(
      <Routes>
        <Route path="/v/:code/squads" element={<PublicSquadsPage />} />
      </Routes>,
      { route: '/v/CODE/squads' },
    );
    expect(await screen.findByText('Virat')).toBeInTheDocument();
    await userEvent.click(screen.getAllByRole('button', { name: /Kings/i })[0]);
    await userEvent.click(screen.getByRole('button', { name: /All \(1\)/i }));
    await userEvent.click(screen.getByRole('button', { name: /Collapse Kings/i }));
    cleanup();

    // ViewerOverviewPage error & standby states
    fetchMock.mockImplementationOnce(async () => new Response(JSON.stringify({ detail: 'Not found' }), { status: 404 }));
    renderWithProviders(
      <Routes>
        <Route path="/v/:code" element={<ViewerOverviewPage />} />
      </Routes>,
      { route: '/v/MISSING' },
    );
    expect(await screen.findByRole('alert')).toHaveTextContent('Not found');
    cleanup();

    // Restore squads mock for Exports tests
    renderWithProviders(
      <Routes>
        <Route path="/v/:code/exports" element={<PublicExportsPage />} />
      </Routes>,
      { route: '/v/CODE/exports' },
    );
    expect(await screen.findByText('Download squads PDF')).toBeInTheDocument();
    expect(await screen.findByText('Virat')).toBeInTheDocument();
    cleanup();

    renderWithProviders(
      <Routes>
        <Route path="/t/:tid/exports" element={<ExportsPage />} />
      </Routes>,
      { route: '/t/t1/exports' },
    );
    expect(await screen.findByText('Download Excel workbook (.xlsx)')).toBeInTheDocument();
    expect(await screen.findByText('Virat')).toBeInTheDocument();
  });

  it('ViewerOverviewPage renders standby mode when no live match or auction', async () => {
    fetchMock.mockImplementation(async (url: string) => {
      if (url === '/api/v1/viewer/STANDBY') {
        return new Response(JSON.stringify({
          tournamentName: 'Standby Cup',
          format: 'KNOCKOUT',
          stage: 'SETUP',
          status: 'ACTIVE',
          oversPerSide: 5,
          playingSide: 6,
          purse: 10000,
          squadSize: 8,
          teamCount: 4,
          asOf: '2026-12-20T10:00:00Z',
          teams: [],
          impact: { totalMatches: 3, requiredPool: 32, auctionPoints: 40000 },
        }), { status: 200 });
      }
      if (url.includes('/fixtures')) return new Response(JSON.stringify({ matches: [] }), { status: 200 });
      if (url.includes('/auction')) return new Response(JSON.stringify({ detail: 'Not started' }), { status: 404 });
      if (url.includes('/leaderboards')) return new Response(JSON.stringify({ mostRuns: [], mostWickets: [], mvp: [] }), { status: 200 });
      return new Response('{}', { status: 200 });
    });
    renderWithProviders(
      <Routes>
        <Route path="/v/:code" element={<ViewerOverviewPage />} />
      </Routes>,
      { route: '/v/STANDBY' },
    );
    expect(await screen.findByText('Standby Cup')).toBeInTheDocument();
    expect(await screen.findByText(/Live activity · waiting to start/i)).toBeInTheDocument();
  });

  it('ViewerOverviewPage renders Auction Paused and nextUpMatch standby', async () => {
    fetchMock.mockImplementation(async (url: string) => {
      if (url === '/api/v1/viewer/PAUSED') {
        return new Response(JSON.stringify({
          tournamentName: 'Paused Cup',
          format: 'LEAGUE',
          stage: 'AUCTION',
          status: 'ACTIVE',
          oversPerSide: 5,
          playingSide: 6,
          purse: 10000,
          squadSize: 8,
          teamCount: 4,
          asOf: '2026-12-20T10:00:00Z',
          teams: [],
          impact: { totalMatches: 6, requiredPool: 32, auctionPoints: 40000 },
        }), { status: 200 });
      }
      if (url.includes('/fixtures')) {
        return new Response(JSON.stringify({
          matches: [{ id: 'm1', stage: 'LEAGUE', status: 'SCHEDULED', homeTeam: { name: 'A' }, awayTeam: { name: 'B' }, date: '2026-12-20', time: '10:00', court: 'C1' }],
        }), { status: 200 });
      }
      if (url.includes('/auction')) return new Response(JSON.stringify({ status: 'PAUSED', round: 1, lot: null, teams: [] }), { status: 200 });
      if (url.includes('/standings/detail')) return new Response(JSON.stringify({ rows: [], unresolvedTiedGroups: [], recordedDraws: [] }), { status: 200 });
      if (url.includes('/leaderboards')) return new Response(JSON.stringify({ mostRuns: [], mostWickets: [], mvp: [] }), { status: 200 });
      return new Response('{}', { status: 200 });
    });

    renderWithProviders(
      <Routes>
        <Route path="/v/:code" element={<ViewerOverviewPage />} />
      </Routes>,
      { route: '/v/PAUSED' },
    );
    expect(await screen.findByText('Auction Paused')).toBeInTheDocument();
    expect(screen.getByText('Waiting for next player…')).toBeInTheDocument();
    fireEvent.keyDown(screen.getByRole('link', { name: /Live auction activity/i }), { key: 'Enter' });
    cleanup();

    // Standby with nextUpMatch (SCHEDULED, no LIVE match, no auctionLive)
    fetchMock.mockImplementation(async (url: string) => {
      if (url === '/api/v1/viewer/NEXTUP') {
        return new Response(JSON.stringify({
          tournamentName: 'Next Up Cup',
          format: 'LEAGUE',
          stage: 'LEAGUE',
          status: 'ACTIVE',
          oversPerSide: 5,
          playingSide: 6,
          purse: 10000,
          squadSize: 8,
          teamCount: 4,
          asOf: '2026-12-20T10:00:00Z',
          teams: [],
          impact: { totalMatches: 6, requiredPool: 32, auctionPoints: 40000 },
        }), { status: 200 });
      }
      if (url.includes('/fixtures')) {
        return new Response(JSON.stringify({
          matches: [{ id: 'm1', stage: 'LEAGUE', status: 'SCHEDULED', homeTeam: { name: 'Alpha' }, awayTeam: { name: 'Beta' }, date: '2026-12-20', time: '10:00', court: 'C1' }],
        }), { status: 200 });
      }
      if (url.includes('/auction')) return new Response(JSON.stringify({ status: 'FINISHED', teams: [] }), { status: 200 });
      if (url.includes('/standings/detail')) return new Response(JSON.stringify({ rows: [], unresolvedTiedGroups: [], recordedDraws: [] }), { status: 200 });
      if (url.includes('/leaderboards')) return new Response(JSON.stringify({ mostRuns: [], mostWickets: [], mvp: [] }), { status: 200 });
      return new Response('{}', { status: 200 });
    });

    renderWithProviders(
      <Routes>
        <Route path="/v/:code" element={<ViewerOverviewPage />} />
      </Routes>,
      { route: '/v/NEXTUP' },
    );
    expect(await screen.findByText(/Next up · no live activity right now/i)).toBeInTheDocument();
    expect(screen.getByText('Alpha v Beta')).toBeInTheDocument();

    // PublicSquadsPage empty & error states + ViewerLayout error state
    fetchMock.mockImplementation(async () => new Response(JSON.stringify({ detail: 'Bad code' }), { status: 404 }));
    renderWithProviders(
      <Routes>
        <Route path="/v/:code" element={<ViewerLayout />} />
      </Routes>,
      { route: '/v/BADCODE' },
    );
    expect(await screen.findByRole('alert')).toHaveTextContent('Bad code');
  });

  it('useTournamentStream tracks SSE events and reconnect status', () => {
    const listeners: Record<string, (e: any) => void> = {};
    const closeMock = vi.fn();
    const instances: MockES[] = [];
    class MockES {
      onerror: (() => void) | null = null;
      constructor() { instances.push(this); }
      addEventListener(type: string, cb: (e: any) => void) {
        listeners[type] = cb;
      }
      close = closeMock;
    }
    vi.stubGlobal('EventSource', MockES);

    function StreamProbe() {
      const status = useTournamentStream('CODE', 't1');
      return <div>status:{status}</div>;
    }
    renderWithProviders(<StreamProbe />);
    expect(screen.getByText('status:connecting')).toBeInTheDocument();

    act(() => listeners.CONNECTED?.({}));
    expect(screen.getByText('status:live')).toBeInTheDocument();

    act(() => listeners.TOURNAMENT_EVENT?.({ data: JSON.stringify({ matchId: 'm1' }) }));
    expect(screen.getByText('status:live')).toBeInTheDocument();

    act(() => instances[0].onerror?.());
    expect(screen.getByText('status:reconnecting')).toBeInTheDocument();
  });

  it('PublicSquadsPage supports search, role/team filters, expand all, empty and error states', async () => {
    const squads = [
      {
        teamName: 'Kings',
        logoUrl: 'https://example.com/k.png',
        pointsLeft: 5000,
        spent: 5000,
        members: [
          { memberId: 'm1', name: 'Virat', role: 'BATSMAN', price: 2000, status: 'ACTIVE', acquiredVia: 'AUCTION' },
          { memberId: 'm2', name: 'Bumrah', role: 'BOWLER', price: 3000, status: 'ACTIVE', acquiredVia: 'AUCTION' },
        ],
      },
      {
        teamName: 'Titans',
        logoUrl: null,
        pointsLeft: 7000,
        spent: 3000,
        members: [
          { memberId: 'm3', name: 'Hardik', role: 'ALL_ROUNDER', price: 3000, status: 'ACTIVE', acquiredVia: 'REPLACEMENT' },
        ],
      },
    ];
    fetchMock.mockImplementation(async () => new Response(JSON.stringify(squads), { status: 200 }));

    renderWithProviders(
      <Routes>
        <Route path="/v/:code/squads" element={<PublicSquadsPage />} />
      </Routes>,
      { route: '/v/CODE/squads' },
    );

    expect(await screen.findByText('Expand all')).toBeInTheDocument();
    await userEvent.click(screen.getByRole('button', { name: 'Expand all' }));
    expect(screen.getByRole('button', { name: 'Compact' })).toBeInTheDocument();

    await userEvent.click(screen.getByRole('button', { name: 'Bowl' }));
    expect(screen.getByText('Bumrah')).toBeInTheDocument();
    await userEvent.click(screen.getByRole('button', { name: 'All' }));

    await userEvent.type(screen.getByLabelText('Search player'), 'Hardik');
    expect(screen.getByText('Hardik')).toBeInTheDocument();
    await userEvent.clear(screen.getByLabelText('Search player'));

    await userEvent.click(screen.getAllByRole('button', { name: /Titans/i })[0]);
    expect(screen.getByText('Hardik')).toBeInTheDocument();
    const cardHead = screen.getAllByRole('button', { name: /Titans/i })[1];
    await userEvent.click(cardHead);
    fireEvent.keyDown(cardHead, { key: 'Enter' });
    cleanup();

    fetchMock.mockImplementation(async () => new Response(JSON.stringify([]), { status: 200 }));
    renderWithProviders(
      <Routes>
        <Route path="/v/:code/squads" element={<PublicSquadsPage />} />
      </Routes>,
      { route: '/v/CODE/squads' },
    );
    expect(await screen.findByRole('button', { name: /All \(0\)/ })).toBeInTheDocument();
    cleanup();

    fetchMock.mockImplementation(async () => new Response(JSON.stringify({ detail: 'Squads failed' }), { status: 500 }));
    renderWithProviders(
      <Routes>
        <Route path="/v/:code/squads" element={<PublicSquadsPage />} />
      </Routes>,
      { route: '/v/CODE/squads' },
    );
    expect(screen.getByLabelText('Loading squads')).toBeInTheDocument();
  });

  it('ViewerOverviewPage renders LiveMatchSpotlight with suspended/chase/lastSixBalls and copy link', async () => {
    vi.stubGlobal('navigator', { clipboard: { writeText: vi.fn().mockResolvedValue(undefined) } });
    fetchMock.mockImplementation(async (url: string) => {
      if (url === '/api/v1/viewer/LIVE1') {
        return new Response(JSON.stringify({
          tournamentName: 'Live Cup',
          format: 'LEAGUE',
          stage: 'LEAGUE',
          status: 'ACTIVE',
          oversPerSide: 5,
          playingSide: 6,
          purse: 10000,
          squadSize: 8,
          teamCount: 4,
          asOf: '2026-12-20T10:00:00Z',
          teams: [],
          impact: { totalMatches: 6, requiredPool: 32, auctionPoints: 40000 },
        }), { status: 200 });
      }
      if (url.includes('/fixtures')) {
        return new Response(JSON.stringify({
          matches: [
            { id: 'm1', stage: 'LEAGUE', status: 'SUSPENDED', homeTeam: { name: 'Kings' }, awayTeam: { name: 'Titans' } },
          ],
        }), { status: 200 });
      }
      if (url.includes('/matches/m1/scoring')) {
        return new Response(JSON.stringify({
          currentInnings: '2',
          battingTeamName: 'Titans',
          oversLimit: 5,
          target: 30,
          score: { runs: 20, wickets: 2, legalBalls: 12 },
          lastSixBalls: ['4', 'W', 'WD+1', 'NB+1', 'RH', '1'],
          strikerName: 'Gill',
          nonStrikerName: 'Hardik',
          bowlerName: 'Bumrah',
        }), { status: 200 });
      }
      if (url.includes('/auction')) {
        return new Response(JSON.stringify({
          status: 'LIVE',
          round: 1,
          lot: { name: 'Virat', openingPrice: 500, highestBid: { amount: 1500, teamName: 'Kings' }, priceGroup: 'Marquee' },
          teams: [],
        }), { status: 200 });
      }
      if (url.includes('/standings/detail')) return new Response(JSON.stringify({ rows: [], unresolvedTiedGroups: [], recordedDraws: [] }), { status: 200 });
      if (url.includes('/leaderboards')) return new Response(JSON.stringify({ mostRuns: [], mostWickets: [], mvp: [] }), { status: 200 });
      return new Response('{}', { status: 200 });
    });

    renderWithProviders(
      <Routes>
        <Route path="/v/:code" element={<ViewerOverviewPage />} />
      </Routes>,
      { route: '/v/LIVE1' },
    );

    expect(await screen.findByText('Paused')).toBeInTheDocument();
    expect(await screen.findByText('Gill')).toBeInTheDocument();
    expect(screen.getByText('Bumrah')).toBeInTheDocument();
    const copyBtns = screen.getAllByRole('button', { name: 'Copy live link' });
    await userEvent.click(copyBtns[0]);
    await userEvent.click(copyBtns[1]);
    expect(await screen.findByRole('button', { name: 'Auction link copied!' })).toBeInTheDocument();
    fireEvent.keyDown(screen.getByRole('link', { name: /Live match activity/i }), { key: 'Enter' });
    cleanup();

    // ViewerOverviewPage KNOCKOUT bracket + OFFICIAL match + date/time/court/winnerTeam
    fetchMock.mockImplementation(async (url: string) => {
      if (url === '/api/v1/viewer/KO1') {
        return new Response(JSON.stringify({
          tournamentName: 'KO Cup',
          format: 'KNOCKOUT',
          stage: 'KNOCKOUT',
          status: 'ACTIVE',
          oversPerSide: 5,
          playingSide: 6,
          purse: 10000,
          squadSize: 8,
          teamCount: 4,
          asOf: '2026-12-20T10:00:00Z',
          teams: [{ name: 'Kings', logoUrl: '/k.png' }],
          impact: { totalMatches: 3, requiredPool: 24, auctionPoints: 40000 },
        }), { status: 200 });
      }
      if (url.includes('/fixtures')) {
        return new Response(JSON.stringify({
          matches: [
            { id: 'm1', stage: 'KNOCKOUT', round: 1, slotLabel: 'Final', status: 'OFFICIAL', date: '2026-12-20', time: '16:00', court: 'C1', homeTeam: { name: 'Kings' }, awayTeam: { name: 'Titans' }, winnerTeam: { name: 'Kings' } },
          ],
        }), { status: 200 });
      }
      if (url.includes('/auction')) return new Response(JSON.stringify({ status: 'FINISHED', teams: [] }), { status: 200 });
      if (url.includes('/leaderboards')) return new Response(JSON.stringify({ mostRuns: [], mostWickets: [], mvp: [] }), { status: 200 });
      return new Response('{}', { status: 200 });
    });
    renderWithProviders(
      <Routes>
        <Route path="/v/:code" element={<ViewerOverviewPage />} />
      </Routes>,
      { route: '/v/KO1' },
    );
    expect(await screen.findByText('Knockout Bracket')).toBeInTheDocument();
    cleanup();

    // ViewerOverviewPage SUPER_OVER null score, Space/Tab keyDown, and LEAGUE standings rows
    fetchMock.mockImplementation(async (url: string) => {
      if (url === '/api/v1/viewer/SO1') {
        return new Response(JSON.stringify({
          tournamentName: 'SO Cup',
          format: 'LEAGUE',
          stage: 'LEAGUE',
          status: 'ACTIVE',
          oversPerSide: 5,
          playingSide: 6,
          purse: 10000,
          squadSize: 8,
          teamCount: 4,
          asOf: '2026-12-20T10:00:00Z',
          teams: [],
          impact: { totalMatches: 6, requiredPool: 32, auctionPoints: 40000 },
        }), { status: 200 });
      }
      if (url.includes('/fixtures')) {
        return new Response(JSON.stringify({
          matches: [
            { id: 'm1', stage: 'LEAGUE', status: 'SUPER_OVER', homeTeam: null, awayTeam: null, homePlaceholder: 'Q1', awayPlaceholder: 'Q2' },
          ],
        }), { status: 200 });
      }
      if (url.includes('/matches/m1/scoring')) {
        return new Response(JSON.stringify({ currentInnings: 'SO1', battingTeamName: 'Q1', oversLimit: 1, target: null, score: null, lastSixBalls: [] }), { status: 200 });
      }
      if (url.includes('/auction')) return new Response(JSON.stringify({ status: 'FINISHED', teams: [] }), { status: 200 });
      if (url.includes('/standings/detail')) {
        return new Response(JSON.stringify({
          rows: [{ teamId: 'tm1', teamName: 'Kings', played: 1, won: 1, lost: 0, tied: 0, noResult: 0, points: 2, nrr: 0, nrrDetails: [] }],
          unresolvedTiedGroups: [],
          recordedDraws: [],
        }), { status: 200 });
      }
      if (url.includes('/leaderboards')) return new Response(JSON.stringify({ mostRuns: [], mostWickets: [], mvp: [] }), { status: 200 });
      return new Response('{}', { status: 200 });
    });
    renderWithProviders(
      <Routes>
        <Route path="/v/:code" element={<ViewerOverviewPage />} />
      </Routes>,
      { route: '/v/SO1' },
    );
    expect(await screen.findByText('Super Over Live')).toBeInTheDocument();
    const linkCard = screen.getByRole('link', { name: /Live match activity/i });
    fireEvent.keyDown(linkCard, { key: 'Tab' });
    fireEvent.keyDown(linkCard, { key: ' ' });
    cleanup();

    // PublicExportsPage & ExportsPage empty teams & error states
    fetchMock.mockImplementation(async () => new Response(JSON.stringify({ detail: 'Exports failed' }), { status: 500 }));
    renderWithProviders(
      <Routes>
        <Route path="/v/:code/exports" element={<PublicExportsPage />} />
      </Routes>,
      { route: '/v/ERR/exports' },
    );
    expect(await screen.findByText(/Loading/i)).toBeInTheDocument();
    cleanup();

    fetchMock.mockImplementation(async () => new Response(JSON.stringify([]), { status: 200 }));
    renderWithProviders(
      <Routes>
        <Route path="/t/:tid/exports" element={<ExportsPage />} />
      </Routes>,
      { route: '/t/t1/exports' },
    );
    expect(await screen.findByText('Download Excel workbook (.xlsx)')).toBeInTheDocument();
  });

  it('PublicExportsPage renders error, empty squads, and team with no active players', async () => {
    fetchMock.mockResolvedValueOnce(new Response(JSON.stringify({ detail: 'Squads unavailable' }), { status: 500 }));
    renderWithProviders(
      <Routes>
        <Route path="/v/:code/exports" element={<PublicExportsPage />} />
      </Routes>,
      { route: '/v/E1/exports' },
    );
    expect(await screen.findByRole('alert')).toHaveTextContent('Squads unavailable');
    cleanup();

    fetchMock.mockResolvedValueOnce(new Response(JSON.stringify([]), { status: 200 }));
    renderWithProviders(
      <Routes>
        <Route path="/v/:code/exports" element={<PublicExportsPage />} />
      </Routes>,
      { route: '/v/E2/exports' },
    );
    expect(await screen.findByText('No squads available yet.')).toBeInTheDocument();
    cleanup();

    fetchMock.mockResolvedValueOnce(new Response(JSON.stringify([
      { teamName: 'Kings', teamCardPath: '/cards/kings.png', members: [] },
    ]), { status: 200 }));
    renderWithProviders(
      <Routes>
        <Route path="/v/:code/exports" element={<PublicExportsPage />} />
      </Routes>,
      { route: '/v/E3/exports' },
    );
    expect(await screen.findByText('No players assigned yet.')).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Team card PNG' })).toBeInTheDocument();
  });
});
