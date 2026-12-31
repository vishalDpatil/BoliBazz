import { fireEvent, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { Route, Routes } from 'react-router-dom';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { renderWithProviders } from '../../test/testUtils';
import { SetupPage } from './SetupPage';

const navigateMock = vi.fn();
vi.mock('react-router-dom', async () => {
  const actual = await vi.importActual<typeof import('react-router-dom')>('react-router-dom');
  return { ...actual, useNavigate: () => navigateMock };
});

function makeRulesView(overrides: Record<string, unknown> = {}) {
  return {
    version: 1,
    rules: {
      format: 'LEAGUE_PLAYOFFS',
      roundRobin: 'SINGLE',
      playoffFormat: 'TOP4',
      teamCount: 6,
      squadSize: 8,
      playingSide: 6,
      batMin: 2,
      batMax: 4,
      bowlMin: 2,
      bowlMax: 4,
      arMin: 0,
      arMax: 4,
      purse: 10000,
      basePrice: 500,
      minIncrement: 100,
      topupMax: 0,
      topupPoints: 0,
      topupFeeInr: 0,
      oversPerSide: 10,
      bowlingPatternType: 'CUSTOM',
      bowlingPattern: [2, 1, 1],
      lastBatterPlaysAlone: true,
      soloRunCounting: 'ALL',
      freeHit: true,
      tiePolicy: 'LEAGUE_POINT_KNOCKOUT_SUPER_OVER',
      requireOrganizerResultApproval: false,
      pointsWin: 2,
      pointsTie: 1,
      pointsNoResult: 1,
      pointsLoss: 0,
      registrationFeeInr: 100,
      photoRequired: true,
      refundBeforeAuction: 'FULL',
      refundReleasedUnapproved: 'FULL',
      refundAfterAuctionStart: 'NONE',
    },
    locks: {},
    warnings: [{ field: 'oversPerSide', message: 'Check overs' }],
    impact: {
      requiredPool: 48,
      rolePool: { batsman: { min: 12, max: 24 }, bowler: { min: 12, max: 24 }, allRounder: { min: 0, max: 24 } },
      leagueMatches: 15,
      playoffMatches: 3,
      knockoutMatches: null,
      totalMatches: 18,
      auctionPoints: 60000,
      minimumSpend: 24000,
      bowlersNeeded: 3,
    },
    ...overrides,
  };
}

describe('SetupPage and setup components', () => {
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

  it('renders SetupPage, previews changes, saves rules, and manages price groups and tournament options', async () => {
    let priceGroups = [{ id: 'pg1', name: 'Gold', price: 1000, version: 1 }];
    let tournament: any = { id: 't1', name: 'Diwali Cup', status: 'ACTIVE', stage: 'SETUP' };

    fetchMock.mockImplementation(async (url: string, init?: RequestInit) => {
      if (url === '/api/v1/tournaments/t1/rules' && (!init?.method || init.method === 'GET')) {
        return new Response(JSON.stringify(makeRulesView()), { status: 200 });
      }
      if (url === '/api/v1/tournaments/t1' && (!init?.method || init.method === 'GET')) {
        return new Response(JSON.stringify(tournament), { status: 200 });
      }
      if (url === '/api/v1/tournaments/t1/progress') {
        return new Response(JSON.stringify({ nextStep: { label: 'Name teams', link: '/t/t1/teams' } }), { status: 200 });
      }
      if (url === '/api/v1/tournaments/t1/access') {
        return new Response(JSON.stringify({ viewerCode: 'V1', scorer: null }), { status: 200 });
      }
      if (url === '/api/v1/tournaments/t1/price-groups' && (!init?.method || init.method === 'GET')) {
        return new Response(JSON.stringify(priceGroups), { status: 200 });
      }
      if (url === '/api/v1/tournaments/t1/price-groups' && init?.method === 'POST') {
        priceGroups = [...priceGroups, { id: 'pg2', name: 'Platinum', price: 2000, version: 1 }];
        return new Response(JSON.stringify(priceGroups[1]), { status: 201 });
      }
      if (url === '/api/v1/tournaments/t1/price-groups/pg1' && init?.method === 'PATCH') {
        priceGroups = [{ id: 'pg1', name: 'Gold', price: 1500, version: 2 }, ...priceGroups.slice(1)];
        return new Response(JSON.stringify(priceGroups[0]), { status: 200 });
      }
      if (url === '/api/v1/tournaments/t1/rules/preview') {
        return new Response(
          JSON.stringify({
            violations: [],
            warnings: [],
            impact: makeRulesView().impact,
            changes: { totalMatches: [18, 28] },
          }),
          { status: 200 },
        );
      }
      if (url === '/api/v1/tournaments/t1/rules' && init?.method === 'PUT') {
        return new Response(JSON.stringify(makeRulesView({ version: 2 })), { status: 200 });
      }
      if (url === '/api/v1/tournaments/t1/archive') {
        tournament = { ...tournament, status: 'ARCHIVED' };
        return new Response(JSON.stringify(tournament), { status: 200 });
      }
      if (url === '/api/v1/tournaments/t1/unarchive') {
        tournament = { ...tournament, status: 'ACTIVE' };
        return new Response(JSON.stringify(tournament), { status: 200 });
      }
      return new Response('{}', { status: 200 });
    });

    renderWithProviders(
      <Routes>
        <Route path="/t/:tid/setup" element={<SetupPage />} />
      </Routes>,
      { route: '/t/t1/setup' },
    );

    expect(await screen.findByText(/Diwali Cup/)).toBeInTheDocument();
    expect(screen.getByText('Check overs')).toBeInTheDocument();

    // Switch template
    await userEvent.click(screen.getByRole('button', { name: /League tournament/i }));
    await userEvent.click(screen.getByRole('button', { name: /Custom setup/i }));

    // Open Match rules and change bowling pattern
    await userEvent.click(screen.getByText('Match rules'));
    await userEvent.selectOptions(screen.getByLabelText('Bowling'), 'CUSTOM');
    const patternInput = screen.getByLabelText(/Custom pattern/i);
    fireEvent.change(patternInput, { target: { value: '2-2-1' } });

    // Save settings
    await waitFor(() => expect(screen.getByRole('button', { name: 'Save settings' })).toBeEnabled());
    await userEvent.click(screen.getByRole('button', { name: 'Save settings' }));
    expect((await screen.findAllByText(/Settings saved/i)).length).toBeGreaterThan(0);

    // Archive tournament via ManageCard
    await userEvent.click(screen.getByText(/More tournament options/i));
    await userEvent.click(screen.getByRole('button', { name: 'Archive' }));
    expect(await screen.findByText(/Archived: read-only/i)).toBeInTheDocument();

    // Unarchive, Rename, Save as template
    vi.spyOn(window, 'prompt').mockReturnValueOnce('Diwali Cup 2').mockReturnValueOnce('My Template');
    vi.spyOn(window, 'confirm').mockReturnValue(true);
    await userEvent.click(screen.getByRole('button', { name: 'Unarchive' }));
    await userEvent.click(screen.getByRole('button', { name: 'Rename' }));
    await userEvent.click(screen.getByRole('button', { name: 'Save settings as template' }));

    // PriceGroupsCard: expand, edit existing, add new
    await userEvent.click(screen.getByText('Price groups'));
    await userEvent.click(screen.getByRole('button', { name: 'Change price' }));
    await userEvent.clear(screen.getByLabelText('Price for Gold'));
    await userEvent.type(screen.getByLabelText('Price for Gold'), '1500');
    await userEvent.click(screen.getAllByRole('button', { name: 'Save' })[0]);

    await userEvent.type(screen.getByLabelText('Group name'), 'Platinum');
    await userEvent.type(screen.getByLabelText('Price (points)'), '2000');
    await userEvent.click(screen.getByRole('button', { name: 'Add price group' }));
    expect(await screen.findByText('Platinum')).toBeInTheDocument();
    await userEvent.click(screen.getAllByRole('button', { name: 'Remove' })[0]);

    // RuleField int stepper + bool select + direct input
    await userEvent.click(screen.getByText('Teams and squads'));
    await userEvent.click(screen.getByRole('button', { name: 'Increase Number of teams' }));
    await userEvent.click(screen.getByRole('button', { name: 'Decrease Number of teams' }));
    const teamCountInput = screen.getByLabelText('Number of teams');
    fireEvent.change(teamCountInput, { target: { value: '8' } });
    await userEvent.selectOptions(screen.getByLabelText('Free hit after a no-ball'), 'no');
    await userEvent.selectOptions(screen.getByLabelText('Format'), 'LEAGUE_PLAYOFFS');

    // Delete tournament via ManageCard
    await userEvent.click(screen.getByRole('button', { name: 'Delete' }));
  });

  it('SetupPage handles 409 conflict Reload and TEAM_REMOVAL_NEEDS_CONFIRMATION and blocking violations', async () => {
    let calls = 0;
    fetchMock.mockImplementation(async (url: string, init?: RequestInit) => {
      if (url === '/api/v1/tournaments/t1/rules' && (!init?.method || init.method === 'GET')) {
        return new Response(JSON.stringify(makeRulesView()), { status: 200 });
      }
      if (url === '/api/v1/tournaments/t1') return new Response(JSON.stringify({ id: 't1', name: 'Cup', status: 'ACTIVE' }), { status: 200 });
      if (url === '/api/v1/tournaments/t1/progress') return new Response(JSON.stringify({ nextStep: { label: 'Teams', link: '/t/t1/teams' } }), { status: 200 });
      if (url === '/api/v1/tournaments/t1/access') return new Response(JSON.stringify({ viewerCode: 'V1', scorer: { username: 'sc1', status: 'ACTIVE' } }), { status: 200 });
      if (url === '/api/v1/tournaments/t1/price-groups') return new Response(JSON.stringify([]), { status: 200 });
      if (url === '/api/v1/tournaments/t1/rules/preview' && init?.method === 'POST') {
        return new Response(JSON.stringify({ violations: [], warnings: [], changes: [], impact: {} }), { status: 200 });
      }
      if (url.startsWith('/api/v1/tournaments/t1/rules') && init?.method === 'PUT') {
        calls++;
        if (calls === 1) {
          return new Response(JSON.stringify({ code: 'STALE', detail: 'Changed elsewhere. Reload to continue.' }), { status: 409 });
        }
        if (calls === 2) {
          return new Response(JSON.stringify({ code: 'TEAM_REMOVAL_NEEDS_CONFIRMATION', detail: 'Remove 2 teams?' }), { status: 422 });
        }
        return new Response(JSON.stringify(makeRulesView({ version: 2 })), { status: 200 });
      }
      return new Response('{}', { status: 200 });
    });
    vi.spyOn(window, 'confirm').mockReturnValue(true);

    renderWithProviders(
      <Routes>
        <Route path="/t/:tid/setup" element={<SetupPage />} />
      </Routes>,
      { route: '/t/t1/setup' },
    );

    expect(await screen.findByText(/Cup/)).toBeInTheDocument();
    const saveBtn = screen.getByRole('button', { name: 'Save settings' });
    await waitFor(() => expect(saveBtn).toBeEnabled());
    await userEvent.click(saveBtn);
    expect(await screen.findByRole('button', { name: 'Reload' })).toBeInTheDocument();
    await userEvent.click(screen.getByRole('button', { name: 'Reload' }));

    await waitFor(() => expect(screen.getByRole('button', { name: 'Save settings' })).toBeEnabled());
    await userEvent.click(screen.getByRole('button', { name: 'Save settings' }));
    expect((await screen.findAllByText(/Settings saved/i)).length).toBeGreaterThan(0);

    // ManageCard Archive error & Delete error when tournament is ARCHIVED
    fetchMock.mockImplementation(async (url: string, init?: RequestInit) => {
      if (url === '/api/v1/tournaments/t1/rules') return new Response(JSON.stringify(makeRulesView({ version: 2 })), { status: 200 });
      if (url === '/api/v1/tournaments/t1' && (!init?.method || init.method === 'GET')) {
        return new Response(JSON.stringify({ id: 't1', name: 'Cup', status: 'ARCHIVED' }), { status: 200 });
      }
      if (url === '/api/v1/tournaments/t1' && init?.method === 'DELETE') {
        return new Response(JSON.stringify({ detail: 'Cannot delete live tournament' }), { status: 409 });
      }
      if (url.endsWith('/unarchive')) return new Response(JSON.stringify({ detail: 'Cannot unarchive' }), { status: 409 });
      return new Response('[]', { status: 200 });
    });
    vi.spyOn(window, 'confirm').mockReturnValue(true);
    await userEvent.click(screen.getByText(/More tournament options/i));
    await userEvent.click(screen.getByRole('button', { name: /Archive|Unarchive/i }));
    await userEvent.click(screen.getByRole('button', { name: 'Delete' }));
    expect(await screen.findByText(/Cannot delete live tournament/i)).toBeInTheDocument();
  });
});
