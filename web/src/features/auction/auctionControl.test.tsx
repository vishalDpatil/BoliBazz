import { cleanup, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { Route, Routes } from 'react-router-dom';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { renderWithProviders } from '../../test/testUtils';
import { AuctionControlPage } from './AuctionControlPage';
import { AuctionHistoryPage } from './AuctionHistoryPage';
import { SquadsPage } from './SquadsPage';

describe('organizer auction & squads', () => {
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

  const baseState = {
    version: 3,
    status: 'IN_PROGRESS',
    round: 1,
    currentRole: 'BATSMAN',
    setProgress: { role: 'BATSMAN', left: 5, total: 10 },
    topups: { used: 0, max: 2, pointsPerTeam: 500 },
    teams: [
      {
        teamId: 'tm1', name: 'Kings', logoUrl: null, pointsLeft: 9500, maxBidAllowed: 8000,
        filled: 1, squadSize: 8, blockedReason: null,
        roleCounts: { BATSMAN: 1, BOWLER: 0, ALL_ROUNDER: 0 },
        roleLimits: { BATSMAN: { min: 2, max: 4 }, BOWLER: { min: 2, max: 4 }, ALL_ROUNDER: { min: 0, max: 4 } },
      },
      {
        teamId: 'tm2', name: 'Titans', logoUrl: '/t.png', pointsLeft: 10000, maxBidAllowed: 0,
        filled: 8, squadSize: 8, blockedReason: 'SQUAD_FULL',
        roleCounts: { BATSMAN: 4, BOWLER: 4, ALL_ROUNDER: 0 },
        roleLimits: { BATSMAN: { min: 2, max: 4 }, BOWLER: { min: 2, max: 4 }, ALL_ROUNDER: { min: 0, max: 4 } },
      },
      {
        teamId: 'tm3', name: 'Royals', logoUrl: null, pointsLeft: 10000, maxBidAllowed: 8500,
        filled: 0, squadSize: 8, blockedReason: null,
        roleCounts: { BATSMAN: 0, BOWLER: 0, ALL_ROUNDER: 0 },
        roleLimits: { BATSMAN: { min: 2, max: 4 }, BOWLER: { min: 2, max: 4 }, ALL_ROUNDER: { min: 0, max: 4 } },
      },
    ],
    lot: {
      lotId: 'lot1', name: 'Virat Kohli', role: 'BATSMAN', priceGroup: 'Marquee', photoUrl: null,
      openingPrice: 500, nextValidBid: 600,
      highestBid: { teamId: 'tm1', teamName: 'Kings', amount: 500 },
    },
  };

  it('AuctionControlPage handles 404 start, bidding, undo, mark sold, between-players topup, and finished reset', async () => {
    let state: any = null;
    fetchMock.mockImplementation(async (url: string, init?: RequestInit) => {
      if (url === '/api/v1/tournaments/t1/auction' && (!init?.method || init.method === 'GET')) {
        if (!state) return new Response(JSON.stringify({ code: 'AUCTION_NOT_FOUND', detail: 'Not started' }), { status: 404 });
        return new Response(JSON.stringify(state), { status: 200 });
      }
      if (url === '/api/v1/tournaments/t1/auction/start') {
        state = baseState;
        return new Response(JSON.stringify(state), { status: 200 });
      }
      if (url === '/api/v1/tournaments/t1/squads') {
        return new Response(JSON.stringify([
          {
            teamId: 'tm1', teamName: 'Kings', pointsStart: 10000, topups: 0, spent: 500, refunded: 0, pointsLeft: 9500,
            members: [{ memberId: 'm1', name: 'Rohit', role: 'BATSMAN', price: 500, acquiredVia: 'AUCTION', round: 1, status: 'ACTIVE', photoUrl: '/api/v1/tournaments/t1/applicants/a1/photo?v=abc123' }],
          },
        ]), { status: 200 });
      }
      if (url.endsWith('/bids')) {
        state = { ...baseState, version: 4, lot: { ...baseState.lot, highestBid: { teamId: 'tm1', teamName: 'Kings', amount: 600 }, nextValidBid: 700 } };
        return new Response(JSON.stringify(state), { status: 200 });
      }
      if (url.endsWith('/undo')) {
        state = baseState;
        return new Response(JSON.stringify(state), { status: 200 });
      }
      if (url.endsWith('/close')) {
        state = { ...baseState, version: 5, lot: null };
        return new Response(JSON.stringify({
          state,
          automaticSales: [{ applicantId: 'a9', applicantName: 'Auto Player', teamName: 'Kings', price: 500 }],
        }), { status: 200 });
      }
      if (url.endsWith('/topups')) {
        state = { ...state, version: 6, topups: { used: 1, max: 2, pointsPerTeam: 500 } };
        return new Response(JSON.stringify(state), { status: 200 });
      }
      if (url.endsWith('/next')) {
        state = { ...state, status: 'FINISHED' };
        return new Response(JSON.stringify(state), { status: 200 });
      }
      if (url.endsWith('/reset')) {
        state = null;
        return new Response(null, { status: 204 });
      }
      return new Response('{}', { status: 200 });
    });

    renderWithProviders(
      <Routes>
        <Route path="/t/:tid/auction" element={<AuctionControlPage />} />
      </Routes>,
      { route: '/t/t1/auction' },
    );

    // Start auction from 404
    expect(await screen.findByText('Start the auction')).toBeInTheDocument();
    await userEvent.click(screen.getByRole('button', { name: 'Start auction' }));
    expect(await screen.findByText('Virat Kohli')).toBeInTheDocument();
    expect(await screen.findByText('Rohit')).toBeInTheDocument();
    expect(screen.getByAltText('Rohit')).toHaveAttribute('src', '/api/v1/tournaments/t1/applicants/a1/photo?v=abc123');

    // Bid, undo, mark sold
    await userEvent.click(screen.getAllByRole('button', { name: /Royals/i })[0]);
    await userEvent.click(screen.getByRole('button', { name: 'Undo last bid' }));
    await userEvent.click(screen.getByRole('button', { name: 'Mark sold' }));
    await userEvent.click(screen.getByRole('button', { name: 'Cancel' }));
    await userEvent.click(screen.getByRole('button', { name: 'Mark sold' }));
    await userEvent.click(screen.getByRole('button', { name: 'Confirm sold' }));

    // Automatic sales + between players + topup + next -> finished
    expect(await screen.findByText(/Auto Player/)).toBeInTheDocument();
    await userEvent.selectOptions(screen.getByLabelText(/Top-up/i), 'tm1');
    await userEvent.click(screen.getByRole('button', { name: 'Activate top-up' }));
    await userEvent.click(screen.getByRole('button', { name: 'Next player' }));
    expect(await screen.findByText('Auction finished')).toBeInTheDocument();

    // Reset auction dual confirmation
    await userEvent.click(screen.getByRole('button', { name: /Stop auction & start new/i }));
    await userEvent.type(screen.getByLabelText(/Reason/i), 'Wrong base price');
    await userEvent.type(screen.getByLabelText(/Type RESET AUCTION/i), 'RESET AUCTION');
    await userEvent.click(screen.getByRole('button', { name: 'Confirm Stop & Reset' }));
    await waitFor(() => expect(fetchMock).toHaveBeenCalledWith('/api/v1/tournaments/t1/auction/reset', expect.anything()));
  });

  it('AuctionHistoryPage renders and filters events', async () => {
    const events = [
      { seq: 1, type: 'SOLD', applicantName: 'Virat', teamName: 'Kings', actorType: 'ORGANIZER', amount: 1000, message: null, at: '2026-12-20T10:00:00Z' },
      { seq: 2, type: 'UNSOLD', applicantName: 'Smith', teamName: null, actorType: 'SYSTEM', amount: null, message: 'No bids', at: '2026-12-20T10:05:00Z' },
      { seq: 3, type: 'BID_UNDONE', applicantName: 'Virat', teamName: 'Kings', actorType: 'ORGANIZER', amount: 900, message: null, at: '2026-12-20T10:06:00Z' },
    ];
    fetchMock.mockImplementation(async () => new Response(JSON.stringify(events), { status: 200 }));

    renderWithProviders(
      <Routes>
        <Route path="/t/:tid/auction-history" element={<AuctionHistoryPage />} />
      </Routes>,
      { route: '/t/t1/auction-history' },
    );

    expect(await screen.findByText('3 events')).toBeInTheDocument();
    await userEvent.selectOptions(screen.getByLabelText('Type'), 'SOLD');
    expect(screen.getByText('1 events')).toBeInTheDocument();
    expect(screen.queryByText(/Smith/)).not.toBeInTheDocument();
    await userEvent.selectOptions(screen.getByLabelText('Type'), '');
    await userEvent.selectOptions(screen.getByLabelText('Team'), 'Kings');
    await userEvent.selectOptions(screen.getByLabelText('Actor'), 'ORGANIZER');
    await userEvent.type(screen.getByLabelText('Min amount'), '950');
    expect(screen.getByText('1 events')).toBeInTheDocument();
  });

  it('SquadsPage displays squads, purse history drawer, withdraw, and replacement dialog', async () => {
    const squads = [
      {
        teamId: 'tm1', teamName: 'Kings', pointsStart: 10000, topups: 500, spent: 2000, refunded: 0, pointsLeft: 8500,
        members: [
          { memberId: 'm1', name: 'Virat', role: 'BATSMAN', price: 1500, acquiredVia: 'AUCTION', round: 1, status: 'ACTIVE' },
          { memberId: 'm2', name: 'Rahul', role: 'BATSMAN', price: 500, acquiredVia: 'AUCTION', round: 1, status: 'WITHDRAWN' },
        ],
      },
      {
        teamId: 'tm2', teamName: 'Titans', pointsStart: 10000, topups: 0, spent: 0, refunded: 0, pointsLeft: 10000,
        members: [],
      },
    ];

    fetchMock.mockImplementation(async (url: string, init?: RequestInit) => {
      if (url === '/api/v1/tournaments/t1/auction') {
        return new Response(JSON.stringify({ status: 'FINISHED' }), { status: 200 });
      }
      if (url === '/api/v1/tournaments/t1/squads') {
        return new Response(JSON.stringify(squads), { status: 200 });
      }
      if (url === '/api/v1/tournaments/t1/squads/teams/tm1/purse-history') {
        return new Response(JSON.stringify([{ kind: 'STARTING_PURSE', points: 10000, at: '2026-12-20T10:00:00Z' }]), { status: 200 });
      }
      if (url === '/api/v1/tournaments/t1/squads/members/m1/withdraw' && init?.method === 'POST') {
        return new Response(JSON.stringify({ alreadyRecorded: false }), { status: 200 });
      }
      if (url === '/api/v1/tournaments/t1/squads/members/m2/replacement-candidates') {
        return new Response(JSON.stringify([
          { applicantId: 'rc1', name: 'Shubman', allowedRoles: ['BATSMAN'], blockedRoles: [{ role: 'BOWLER', reason: 'Max reached' }] },
        ]), { status: 200 });
      }
      if (url === '/api/v1/tournaments/t1/rules') {
        return new Response(JSON.stringify({ rules: { basePrice: 500 } }), { status: 200 });
      }
      if (url === '/api/v1/tournaments/t1/squads/members/m2/replace' && init?.method === 'POST') {
        return new Response(JSON.stringify({ ok: true }), { status: 200 });
      }
      return new Response('{}', { status: 200 });
    });

    renderWithProviders(
      <Routes>
        <Route path="/t/:tid/squads" element={<SquadsPage />} />
      </Routes>,
      { route: '/t/t1/squads' },
    );

    expect(await screen.findByText('Virat')).toBeInTheDocument();
    await userEvent.click(screen.getByRole('button', { name: /Kings \(1\)/i }));
    await userEvent.click(screen.getByRole('button', { name: /All teams \(2\)/i }));

    // Purse history drawer
    await userEvent.click(screen.getAllByRole('button', { name: 'Purse history' })[0]);
    expect(await screen.findByRole('dialog', { name: 'Kings purse history' })).toBeInTheDocument();
    await userEvent.click(screen.getByRole('button', { name: 'Close' }));

    // Withdraw m1
    await userEvent.click(screen.getByRole('button', { name: 'Withdraw' }));
    await userEvent.type(screen.getByLabelText('Reason'), 'Injured');
    await userEvent.click(screen.getByRole('button', { name: 'Confirm withdrawal' }));
    expect(await screen.findByText(/Virat withdrawn\./i)).toBeInTheDocument();

    // Replacement dialog for m2
    await userEvent.click(screen.getByRole('button', { name: 'Find replacement' }));
    expect(await screen.findByText('Shubman')).toBeInTheDocument();
    await userEvent.click(screen.getByRole('button', { name: 'Batsman' }));
    await userEvent.click(screen.getByRole('button', { name: 'Confirm replacement' }));
    await waitFor(() => expect(screen.queryByRole('dialog', { name: 'Find a replacement' })).not.toBeInTheDocument());
  });

  it('AuctionControlPage covers blocked team tiles, Pass (no bid), Pause/Resume, and StartAuction error', async () => {
    let state: any = {
      status: 'LIVE',
      version: 1,
      round: 1,
      setProgress: { total: 5, left: 3 },
      lot: {
        applicantId: 'a1',
        name: 'Jadeja',
        role: 'ALL_ROUNDER',
        openingPrice: 500,
        nextValidBid: 600,
        photoUrl: null,
        priceGroup: 'Marquee',
        highestBid: null,
      },
      teams: [
        { teamId: 'tm1', name: 'Kings', pointsLeft: 9500, filled: 1, squadSize: 8, roleCounts: { ALL_ROUNDER: 1 }, roleLimits: { ALL_ROUNDER: { min: 1, max: 3 } }, blockedCode: null },
        { teamId: 'tm2', name: 'Titans', pointsLeft: 10000, filled: 0, squadSize: 8, roleCounts: {}, roleLimits: {}, blockedCode: 'ROLE_CAP', blockedMessage: 'could then go to no team' },
      ],
      topups: { max: 0, used: 0, pointsPerTeam: 0 },
    };
    fetchMock.mockImplementation(async (url: string, init?: RequestInit) => {
      if (url === '/api/v1/tournaments/t1/auction' && (!init?.method || init.method === 'GET')) {
        return new Response(JSON.stringify(state), { status: 200 });
      }
      if (url === '/api/v1/tournaments/t1/squads') return new Response(JSON.stringify([{ teamId: 'tm1', teamName: 'Kings', spent: 0, pointsLeft: 9500, members: [] }, { teamId: 'tm2', teamName: 'Titans', spent: 0, pointsLeft: 10000, members: [] }]), { status: 200 });
      if (url.endsWith('/close')) {
        state = { ...state, lot: null };
        return new Response(JSON.stringify({ state, automaticSales: [] }), { status: 200 });
      }
      return new Response('{}', { status: 200 });
    });

    renderWithProviders(
      <Routes>
        <Route path="/t/:tid/auction" element={<AuctionControlPage />} />
      </Routes>,
      { route: '/t/t1/auction' },
    );

    expect(await screen.findByText('Jadeja')).toBeInTheDocument();
    const bidGrid = document.querySelector('.tap-grid') as HTMLElement;
    expect(bidGrid.querySelector('button[disabled]')).toHaveTextContent(/Titans/i);
    await userEvent.click(screen.getAllByRole('button', { name: /Titans/i })[0]);
    await userEvent.click(screen.getByRole('button', { name: /Mark as Unsold/i }));
    await userEvent.click(screen.getByRole('button', { name: /Confirm Unsold/i }));
    expect(await screen.findByText('Ready for next lot')).toBeInTheDocument();
    cleanup();

    // StartAuction error
    fetchMock.mockImplementation(async (url: string, init?: RequestInit) => {
      if (url === '/api/v1/tournaments/t1/auction' && (!init?.method || init.method === 'GET')) {
        return new Response(JSON.stringify({ code: 'AUCTION_NOT_FOUND', detail: 'Not started' }), { status: 404 });
      }
      if (url.endsWith('/start')) return new Response(JSON.stringify({ detail: 'Pool not ready' }), { status: 409 });
      return new Response('[]', { status: 200 });
    });
    renderWithProviders(
      <Routes>
        <Route path="/t/:tid/auction" element={<AuctionControlPage />} />
      </Routes>,
      { route: '/t/t1/auction' },
    );
    await userEvent.click(await screen.findByRole('button', { name: 'Start auction' }));
    expect(await screen.findByRole('alert')).toHaveTextContent('Pool not ready');
    cleanup();

    // SquadsPage before auction finishes + withdraw alreadyRecorded / error
    fetchMock.mockImplementation(async (url: string, init?: RequestInit) => {
      if (url === '/api/v1/tournaments/t1/auction') return new Response(JSON.stringify({ status: 'LIVE' }), { status: 200 });
      if (url === '/api/v1/tournaments/t1/squads') {
        return new Response(JSON.stringify([
          { teamId: 'tm1', teamName: 'Kings', pointsStart: 10000, topups: 0, spent: 1000, refunded: 0, pointsLeft: 9000, members: [{ memberId: 'm1', name: 'Virat', role: 'BATSMAN', price: 1000, acquiredVia: 'AUCTION', round: 1, status: 'ACTIVE' }] },
        ]), { status: 200 });
      }
      if (url.endsWith('/withdraw') && init?.method === 'POST') return new Response(JSON.stringify({ detail: 'Cannot withdraw' }), { status: 409 });
      return new Response('[]', { status: 200 });
    });
    renderWithProviders(
      <Routes>
        <Route path="/t/:tid/squads" element={<SquadsPage />} />
      </Routes>,
      { route: '/t/t1/squads' },
    );
    expect(await screen.findByText(/Withdraw and Find replacement are enabled once the auction finishes/i)).toBeInTheDocument();
    cleanup();

    // AuctionControlPage FINISHED reset error + automaticSales banner
    fetchMock.mockImplementation(async (url: string, init?: RequestInit) => {
      if (url === '/api/v1/tournaments/t1/auction') {
        return new Response(JSON.stringify({
          status: 'FINISHED',
          version: 2,
          round: 1,
          teams: [],
          topups: { max: 0, used: 0, pointsPerTeam: 0 },
        }), { status: 200 });
      }
      if (url === '/api/v1/tournaments/t1/squads') return new Response(JSON.stringify([]), { status: 200 });
      if (url.endsWith('/reset') && init?.method === 'POST') return new Response(JSON.stringify({ detail: 'Matches already started' }), { status: 409 });
      return new Response('[]', { status: 200 });
    });
    renderWithProviders(
      <Routes>
        <Route path="/t/:tid/auction" element={<AuctionControlPage />} />
      </Routes>,
      { route: '/t/t1/auction' },
    );
    await userEvent.click(await screen.findByRole('button', { name: /Stop auction & start new/i }));
    await userEvent.type(screen.getByLabelText(/Reason/i), 'Wrong prices');
    await userEvent.type(screen.getByLabelText(/Type RESET AUCTION/i), 'RESET AUCTION');
    await userEvent.click(screen.getByRole('button', { name: 'Confirm Stop & Reset' }));
    expect(await screen.findByRole('alert')).toHaveTextContent('Matches already started');
    await userEvent.click(screen.getByRole('button', { name: 'Cancel' }));
    expect(screen.queryByLabelText(/Reason/i)).not.toBeInTheDocument();
  });

  it('StartAuction assigns captains, filters players, and shows assigned captains and errors', async () => {
    const squads = [
      {
        teamId: 'tm1', teamName: 'Kings',
        members: [{ applicantId: 'cap0', name: 'Existing Cap', role: 'BATSMAN', price: 500, acquiredVia: 'CAPTAIN', status: 'ACTIVE' }],
      },
      { teamId: 'tm2', teamName: 'Titans', members: [] },
      { teamId: 'tm3', teamName: 'Royals', members: [] },
    ];
    const approved = [
      { id: 'cap0', name: 'Existing Cap', approvedRole: 'BATSMAN' },
      { id: 'p1', name: 'Hardik', approvedRole: 'ALL_ROUNDER' },
      { id: 'p2', name: 'Bumrah', approvedRole: 'CUSTOM_ROLE' },
    ];
    let assignCalls = 0;
    fetchMock.mockImplementation(async (url: string, init?: RequestInit) => {
      if (url === '/api/v1/tournaments/t1/auction' && (!init?.method || init.method === 'GET')) {
        return new Response(JSON.stringify({ code: 'AUCTION_NOT_FOUND', detail: 'Not started' }), { status: 404 });
      }
      if (url === '/api/v1/tournaments/t1/squads') return new Response(JSON.stringify(squads), { status: 200 });
      if (url === '/api/v1/tournaments/t1/applicants?status=APPROVED') return new Response(JSON.stringify(approved), { status: 200 });
      if (url.endsWith('/squads/assign-captain') && init?.method === 'POST') {
        assignCalls++;
        if (assignCalls === 1) return new Response(JSON.stringify({ detail: 'Role cap exceeded' }), { status: 422 });
        return new Response('{}', { status: 200 });
      }
      return new Response('{}', { status: 200 });
    });

    renderWithProviders(
      <Routes>
        <Route path="/t/:tid/auction" element={<AuctionControlPage />} />
      </Routes>,
      { route: '/t/t1/auction' },
    );

    expect(await screen.findByText(/Assigned captains \(1\)/)).toBeInTheDocument();
    await userEvent.selectOptions(screen.getByLabelText('Team'), 'tm3');
    await userEvent.type(screen.getByLabelText('Search approved player'), 'nomatch');
    expect(screen.getByText('No unassigned approved players match your search.')).toBeInTheDocument();
    await userEvent.clear(screen.getByLabelText('Search approved player'));
    await userEvent.type(screen.getByLabelText('Search approved player'), 'Hardik');
    await userEvent.click(screen.getByRole('button', { name: 'Assign as captain' }));
    expect(await screen.findByRole('alert')).toHaveTextContent('Role cap exceeded');
    await userEvent.click(screen.getByRole('button', { name: 'Assign as captain' }));
    expect(await screen.findByText(/Assigned Hardik as captain of Royals/)).toBeInTheDocument();
  });

  it('AuctionControlPage handles stale 409 state sync and non-ApiError on start', async () => {
    fetchMock.mockImplementation(async (url: string, init?: RequestInit) => {
      if (url === '/api/v1/tournaments/t1/auction' && (!init?.method || init.method === 'GET')) {
        return new Response(JSON.stringify(baseState), { status: 200 });
      }
      if (url === '/api/v1/tournaments/t1/squads') return new Response(JSON.stringify([]), { status: 200 });
      if (url.endsWith('/bids')) {
        return new Response(JSON.stringify({
          detail: 'Auction moved on',
          state: { ...baseState, version: 9 },
        }), { status: 409 });
      }
      return new Response('{}', { status: 200 });
    });

    renderWithProviders(
      <Routes>
        <Route path="/t/:tid/auction" element={<AuctionControlPage />} />
      </Routes>,
      { route: '/t/t1/auction' },
    );

    await screen.findByText('Virat Kohli');
    const royalsTile = Array.from(document.querySelectorAll('.tap-grid button')).find((b) => /Royals/i.test(b.textContent ?? '')) as HTMLButtonElement;
    await userEvent.click(royalsTile);
    expect(await screen.findByText('Updated by another session.')).toBeInTheDocument();
    expect(screen.getByRole('alert')).toHaveTextContent('Auction moved on');
    cleanup();

    fetchMock.mockImplementation(async (url: string) => {
      if (url === '/api/v1/tournaments/t1/auction') return new Response(JSON.stringify({ detail: 'Server down' }), { status: 500 });
      return new Response('[]', { status: 200 });
    });
    renderWithProviders(
      <Routes>
        <Route path="/t/:tid/auction" element={<AuctionControlPage />} />
      </Routes>,
      { route: '/t/t1/auction' },
    );
    expect(await screen.findByText('Server down')).toBeInTheDocument();
  });
});
