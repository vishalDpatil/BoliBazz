import { act, cleanup, fireEvent, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { Route, Routes } from 'react-router-dom';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { renderWithProviders } from '../../test/testUtils';
import { BigScreenPage } from './BigScreenPage';
import { ViewerAuctionPage } from './ViewerAuctionPage';

vi.mock('../viewer/useTournamentStream', () => ({
  useTournamentStream: () => 'connected',
}));

describe('public auction & big screen', () => {
  const fetchMock = vi.fn();

  beforeEach(() => {
    fetchMock.mockReset();
    vi.stubGlobal('fetch', fetchMock);
  });

  afterEach(() => {
    vi.useRealTimers();
    vi.unstubAllGlobals();
    vi.restoreAllMocks();
  });

  it('AC_DSP_03 shows the official winner instead of a chase after the last ball', async () => {
    fetchMock.mockImplementation(async (url: string) => Response.json(url.includes('/fixtures')
      ? { matches: [{ id: 'm1', status: 'OFFICIAL', winnerTeam: { name: 'Kings' } }] }
      : { status: 'OFFICIAL', score: { runs: 8, wickets: 0, legalBalls: 12 }, target: 20,
          oversLimit: 2, currentInnings: '2', lastSixBalls: [], battingCard: [], bowlingCard: [] }));
    renderWithProviders(<Routes><Route path="/v/:code/big-screen" element={<BigScreenPage />} /></Routes>,
      { route: '/v/CODE1234/big-screen?matchId=m1' });
    expect(await screen.findByText('Kings won')).toBeInTheDocument();
    expect(screen.queryByText(/Need 12 runs/)).toBeNull();
  });

  const liveAuction = {
    status: 'IN_PROGRESS',
    round: 1,
    setProgress: { role: 'BATSMAN', left: 4, total: 10 },
    lot: {
      name: 'Virat Kohli',
      role: 'BATSMAN',
      priceGroup: 'Marquee',
      photoUrl: null,
      openingPrice: 500,
      highestBid: { teamName: 'Kings', amount: 1200 },
    },
    lastBids: [{ teamName: 'Kings', amount: 1200 }, { teamName: 'Titans', amount: 1100 }],
    teams: [
      {
        name: 'Kings', logoUrl: null, pointsLeft: 8800, filled: 2, squadSize: 8,
        roleCounts: { BATSMAN: 2, BOWLER: 0, ALL_ROUNDER: 0 },
        roleLimits: { BATSMAN: { min: 2, max: 4 }, BOWLER: { min: 2, max: 4 }, ALL_ROUNDER: { min: 0, max: 4 } },
      },
    ],
    events: [{ seq: 1, type: 'SOLD', teamName: 'Kings', amount: 950 }],
  };

  it('AC_DSP_02 and AC_DSP_04 show each new auction banner, including the final automatic sale, then clear it', async () => {
    vi.useFakeTimers();
    fetchMock
      .mockImplementationOnce(async () => Response.json({ ...liveAuction, latestSeq: 0, events: [] }))
      .mockImplementationOnce(async () => Response.json({
        ...liveAuction,
        latestSeq: 1,
        events: [{ seq: 1, type: 'SOLD', teamName: 'Kings', amount: 950 }],
      }))
      .mockImplementationOnce(async () => Response.json({
        ...liveAuction,
        latestSeq: 2,
        events: [{ seq: 2, type: 'BID_UNDONE' }],
      }))
      .mockImplementationOnce(async () => Response.json({ ...liveAuction, latestSeq: 2, events: [] }))
      .mockImplementation(async (url: string) => {
        if (url.endsWith('/fixtures')) return Response.json({ matches: [] });
        if (url.endsWith('/squads')) return Response.json([]);
        return Response.json({
          ...liveAuction,
          status: 'FINISHED',
          latestSeq: 3,
          events: url.endsWith('afterSeq=2') ? [{ seq: 3, type: 'AUTOMATIC_SALE', teamName: 'Titans', amount: 500 }] : [],
        });
      });

    renderWithProviders(
      <Routes><Route path="/v/:code/big-screen" element={<BigScreenPage />} /></Routes>,
      { route: '/v/CODE1234/big-screen' },
    );

    const tick = async (ms: number) => act(async () => { await vi.advanceTimersByTimeAsync(ms); });
    await tick(0);
    expect(screen.queryByRole('status')).not.toBeInTheDocument();
    await tick(2000);
    expect(screen.getByRole('status')).toHaveTextContent('Sold – Kings – 950');
    await tick(2000);
    expect(screen.getByRole('status')).toHaveTextContent('Sold – Kings – 950');
    await tick(1000);
    expect(screen.getByRole('status')).toHaveTextContent('Bid undone');
    await tick(3000);
    expect(screen.getByRole('status')).toHaveTextContent('Automatic sale – Titans – 500');
    expect(screen.getByRole('heading', { name: 'Auction finished' })).toBeVisible();
    await tick(3000);
    expect(screen.queryByRole('status')).not.toBeInTheDocument();
  });

  it('ViewerAuctionPage renders live auction, team purchased players, standby, and finished states', async () => {
    fetchMock.mockImplementation(async (url: string) => {
      if (url.includes('/auction')) return new Response(JSON.stringify(liveAuction), { status: 200 });
      if (url.includes('/squads')) {
        return new Response(JSON.stringify([
          { teamName: 'Kings', members: [{ name: 'Rohit', role: 'BATSMAN', price: 900, status: 'ACTIVE', photoUrl: '/api/v1/viewer/CODE1234/squads/members/m1/photo?v=abc123' }] },
        ]), { status: 200 });
      }
      return new Response('{}', { status: 200 });
    });

    renderWithProviders(
      <Routes>
        <Route path="/v/:code/auction" element={<ViewerAuctionPage />} />
      </Routes>,
      { route: '/v/CODE1234/auction' },
    );

    expect(await screen.findByText('Virat Kohli')).toBeInTheDocument();
    expect(screen.getAllByText(/1,200/).length).toBeGreaterThan(0);
    expect(await screen.findByText('Rohit')).toBeInTheDocument();
    expect(screen.getByAltText('Rohit')).toHaveAttribute('src', '/api/v1/viewer/CODE1234/squads/members/m1/photo?v=abc123');
  });

  it('BigScreenPage renders live auction, fullscreen toggle, and match scoreboard mode', async () => {
    fetchMock.mockImplementation(async (url: string) => {
      if (url.includes('/auction')) return new Response(JSON.stringify(liveAuction), { status: 200 });
      if (url.includes('/scoring')) {
        return new Response(JSON.stringify({
          status: 'LIVE',
          statusMessage: 'Rain delay cleared',
          freeHitPending: true,
          homeTeamName: 'Kings',
          awayTeamName: 'Titans',
          battingTeamName: 'Kings',
          bowlingTeamName: 'Titans',
          currentInnings: '2',
          oversLimit: 10,
          target: 85,
          score: { runs: 42, wickets: 2, legalBalls: 18 },
          lastSixBalls: ['1', '4', 'W', 'NB+1', 'WD', '0'],
          striker: 's1',
          strikerName: 'Virat',
          nonStriker: 's2',
          nonStrikerName: 'Rohit',
          bowler: 'b1',
          bowlerName: 'Bumrah',
          battingCard: [{ squadMemberId: 's1', runs: 25, ballsFaced: 10 }, { squadMemberId: 's2', runs: 12, ballsFaced: 8 }],
          bowlingCard: [{ squadMemberId: 'b1', legalBalls: 12, runsConceded: 15, wickets: 1 }],
        }), { status: 200 });
      }
      return new Response('{}', { status: 200 });
    });

    // Auction mode
    renderWithProviders(
      <Routes>
        <Route path="/v/:code/big-screen" element={<BigScreenPage />} />
      </Routes>,
      { route: '/v/CODE1234/big-screen' },
    );
    expect(await screen.findByText('Virat Kohli')).toBeInTheDocument();
    expect(screen.getByText('1,200')).toBeInTheDocument();
    fireEvent.keyDown(window, { key: 'f' });

    // Match scoreboard mode
    renderWithProviders(
      <Routes>
        <Route path="/v/:code/big-screen" element={<BigScreenPage />} />
      </Routes>,
      { route: '/v/CODE1234/big-screen?matchId=m1' },
    );
    expect(await screen.findByText('FREE HIT')).toBeInTheDocument();
    expect(screen.getByText(/Need 43 runs off 42 balls/i)).toBeInTheDocument();
    expect(screen.getByText('* Virat')).toBeInTheDocument();
    expect(screen.getByText('Bumrah')).toBeInTheDocument();
  });

  it('BigScreenPage shows FinishedSquadCycle when auction is FINISHED and no live match', async () => {
    fetchMock.mockImplementation(async (url: string) => {
      if (url.includes('/auction')) return new Response(JSON.stringify({ ...liveAuction, status: 'FINISHED', events: [] }), { status: 200 });
      if (url.includes('/fixtures')) return new Response(JSON.stringify({ matches: [] }), { status: 200 });
      if (url.includes('/squads')) {
        return new Response(JSON.stringify([
          { teamName: 'Kings', members: [{ name: 'Virat', role: 'BATSMAN', price: 1500, acquiredVia: 'AUCTION', status: 'ACTIVE' }] },
        ]), { status: 200 });
      }
      return new Response('{}', { status: 200 });
    });

    renderWithProviders(
      <Routes>
        <Route path="/v/:code/big-screen" element={<BigScreenPage />} />
      </Routes>,
      { route: '/v/CODE1234/big-screen' },
    );
    expect(await screen.findByText('Final Squad Showcase')).toBeInTheDocument();
    expect(screen.getByText('Virat')).toBeInTheDocument();
  });

  it('BigScreenPage and ViewerAuctionPage handle NOT_STARTED standby state', async () => {
    fetchMock.mockImplementation(async () => new Response(JSON.stringify({ code: 'AUCTION_NOT_FOUND', detail: 'Not started' }), { status: 404 }));

    renderWithProviders(
      <Routes>
        <Route path="/v/:code/auction" element={<ViewerAuctionPage />} />
      </Routes>,
      { route: '/v/CODE/auction' },
    );
    expect(await screen.findByText('Auction has not started')).toBeInTheDocument();

    renderWithProviders(
      <Routes>
        <Route path="/v/:code/big-screen" element={<BigScreenPage />} />
      </Routes>,
      { route: '/v/CODE/big-screen' },
    );
    expect(await screen.findAllByText('Auction has not started')).not.toHaveLength(0);
  });

  it('BigScreenPage renders between-lots standby, opening bid without photo, lastBids, and FINISHED live match redirect', async () => {
    fetchMock.mockImplementation(async (url: string) => {
      if (url.includes('/auction')) {
        return new Response(JSON.stringify({
          status: 'LIVE',
          round: 1,
          setProgress: { total: 10, left: 4 },
          lot: { name: 'Rohit', role: 'BATSMAN', openingPrice: 500, photoUrl: null, priceGroup: null, highestBid: null },
          lastBids: [{ teamName: 'Kings', amount: 600 }],
          teams: [{ name: 'Kings', pointsLeft: 9000, filled: 1, squadSize: 8, roleCounts: {}, roleLimits: {} }],
          events: [],
        }), { status: 200 });
      }
      return new Response('{}', { status: 200 });
    });

    renderWithProviders(
      <Routes>
        <Route path="/v/:code/big-screen" element={<BigScreenPage />} />
      </Routes>,
      { route: '/v/CODE/big-screen' },
    );
    expect(await screen.findByText('Awaiting Opening Bid')).toBeInTheDocument();
    expect(screen.getByText('Bid History')).toBeInTheDocument();
    cleanup();

    // Between lots (lot: null)
    fetchMock.mockImplementation(async () => new Response(JSON.stringify({
      status: 'LIVE',
      round: 1,
      setProgress: null,
      lot: null,
      lastBids: [],
      teams: [],
      events: [],
    }), { status: 200 }));
    renderWithProviders(
      <Routes>
        <Route path="/v/:code/big-screen" element={<BigScreenPage />} />
      </Routes>,
      { route: '/v/CODE/big-screen' },
    );
    expect(await screen.findByText('Next up')).toBeInTheDocument();
    cleanup();

    // FINISHED with a LIVE match -> renders BigScreenMatchView
    fetchMock.mockImplementation(async (url: string) => {
      if (url.includes('/auction')) return new Response(JSON.stringify({ status: 'FINISHED', round: 1, lot: null, lastBids: [], teams: [], events: [] }), { status: 200 });
      if (url.includes('/fixtures')) return new Response(JSON.stringify({ matches: [{ id: 'm1', status: 'LIVE' }] }), { status: 200 });
      if (url.includes('/squads')) return new Response(JSON.stringify([]), { status: 200 });
      if (url.includes('/scoring')) return new Response(JSON.stringify({ status: 'LIVE', homeTeam: { name: 'Kings' }, awayTeam: { name: 'Titans' }, score: { runs: 10, wickets: 0, legalBalls: 6 }, lastSixBalls: [] }), { status: 200 });
      if (url.includes('/deliveries')) return new Response(JSON.stringify([]), { status: 200 });
      return new Response('{}', { status: 200 });
    });
    renderWithProviders(
      <Routes>
        <Route path="/v/:code/big-screen" element={<BigScreenPage />} />
      </Routes>,
      { route: '/v/CODE/big-screen' },
    );
    expect(await screen.findByText('10/0')).toBeInTheDocument();

    // Fullscreen toggle
    const reqFs = vi.fn().mockResolvedValue(undefined);
    const exitFs = vi.fn().mockResolvedValue(undefined);
    Object.defineProperty(document.documentElement, 'requestFullscreen', { configurable: true, value: reqFs });
    Object.defineProperty(document, 'exitFullscreen', { configurable: true, value: exitFs });
    await userEvent.click(screen.getByRole('button', { name: /Fullscreen/i }));
    expect(reqFs).toHaveBeenCalled();
  });

  it('ViewerAuctionPage covers error state, no-bid without photo, and between-lots standby', async () => {
    fetchMock.mockImplementationOnce(async () => new Response(JSON.stringify({ detail: 'Auction failed' }), { status: 500 }));
    renderWithProviders(
      <Routes>
        <Route path="/v/:code/auction" element={<ViewerAuctionPage />} />
      </Routes>,
      { route: '/v/ERR/auction' },
    );
    expect(await screen.findByRole('alert')).toHaveTextContent('Auction failed');
    cleanup();

    fetchMock.mockImplementation(async (url: string) => {
      if (url.includes('/auction')) {
        return new Response(JSON.stringify({
          status: 'LIVE',
          round: 2,
          setProgress: null,
          lot: { name: 'Bumrah', role: 'BOWLER', openingPrice: 500, photoUrl: null, priceGroup: null, highestBid: null },
          lastBids: [],
          teams: [],
          events: [],
        }), { status: 200 });
      }
      if (url.includes('/squads')) return new Response(JSON.stringify([]), { status: 200 });
      return new Response('{}', { status: 200 });
    });
    renderWithProviders(
      <Routes>
        <Route path="/v/:code/auction" element={<ViewerAuctionPage />} />
      </Routes>,
      { route: '/v/LIVE2/auction' },
    );
    expect(await screen.findByText('Awaiting Opening Bid')).toBeInTheDocument();
    cleanup();

    fetchMock.mockImplementation(async (url: string) => {
      if (url.includes('/auction')) {
        return new Response(JSON.stringify({ status: 'LIVE', round: 2, setProgress: null, lot: null, lastBids: [], teams: [], events: [] }), { status: 200 });
      }
      if (url.includes('/squads')) return new Response(JSON.stringify([]), { status: 200 });
      return new Response('{}', { status: 200 });
    });
    renderWithProviders(
      <Routes>
        <Route path="/v/:code/auction" element={<ViewerAuctionPage />} />
      </Routes>,
      { route: '/v/WAIT/auction' },
    );
    expect(await screen.findByText('Round 2')).toBeInTheDocument();
  });
});
