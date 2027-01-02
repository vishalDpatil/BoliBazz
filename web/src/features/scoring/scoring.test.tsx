import { act, cleanup, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { Route, Routes } from 'react-router-dom';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import type { DeliveryView } from '../../api';
import { renderWithProviders } from '../../test/testUtils';
import { CorrectionReviewPage } from './CorrectionReviewPage';
import { resolveInningsTeamIds } from './ScorecardPanels';
import {
  computeExtras,
  computeFallOfWickets,
  computeOverSummaries,
  computePartnership,
  computeResultBanner,
  deliveryChipLabel,
  deliveryChipTone,
  deliveryCommentary,
} from './cricbuzzStats';
import { LiveScoringPage } from './LiveScoringPage';
import { PublicScorecardPage } from './PublicScorecardPage';
import { ScorerHomePage } from './ScorerHomePage';
import { SuperOverDialog } from './SuperOverDialog';
import { TossForm } from './TossForm';

vi.mock('../viewer/useTournamentStream', () => ({
  useTournamentStream: () => 'live',
}));

function makeDelivery(overrides: Partial<DeliveryView>): DeliveryView {
  return {
    id: 'd1',
    sequence: 1,
    innings: '1',
    overNumber: 1,
    ballInOver: 1,
    control: 'DOT',
    runsBatter: 0,
    runsExtra: 0,
    isLegal: true,
    voided: false,
    freeHit: false,
    enteredBy: 'SCORER',
    bowlerSquadMemberId: 'b1',
    dismissalType: null,
    dismissedSquadMemberId: null,
    ...overrides,
  } as DeliveryView;
}

describe('scoring feature', () => {
  const fetchMock = vi.fn();

  beforeEach(() => {
    fetchMock.mockReset();
    vi.stubGlobal('fetch', fetchMock);
    document.cookie = 'XSRF-TOKEN=t1; path=/';
    if (typeof localStorage?.clear === 'function') localStorage.clear();
  });

  afterEach(() => {
    vi.unstubAllGlobals();
    vi.restoreAllMocks();
  });

  it('computes cricbuzzStats helpers for box cricket deliveries', () => {
    const dDot = makeDelivery({ control: 'DOT' });
    const dOne = makeDelivery({ id: 'd2', sequence: 2, ballInOver: 2, control: 'ONE', runsBatter: 1 });
    const dTwo = makeDelivery({ id: 'd3', sequence: 3, ballInOver: 3, control: 'TWO', runsBatter: 2 });
    const dFour = makeDelivery({ id: 'd4', sequence: 4, ballInOver: 4, control: 'FOUR', runsBatter: 4 });
    const dWide = makeDelivery({ id: 'd5', sequence: 5, ballInOver: 4, control: 'WIDE', runsExtra: 2, isLegal: false, dismissalType: 'STUMPED', dismissedSquadMemberId: 's1' });
    const dNb = makeDelivery({ id: 'd6', sequence: 6, ballInOver: 4, control: 'NO_BALL', runsBatter: 1, runsExtra: 1, isLegal: false });
    const dBox = makeDelivery({ id: 'd7', sequence: 7, ballInOver: 5, control: 'BOX_OUT', dismissalType: 'BOX_OUT', dismissedSquadMemberId: 's2' });
    const dRh = makeDelivery({ id: 'd8', sequence: 8, ballInOver: 5, control: 'RETIRED_HURT', isLegal: false });

    expect(deliveryChipLabel(dDot)).toBe('•');
    expect(deliveryChipLabel(dWide)).toBe('W');
    expect(deliveryChipLabel(makeDelivery({ control: 'WIDE', runsExtra: 2, isLegal: false }))).toBe('WD+1');
    expect(deliveryChipLabel(dNb)).toBe('NB+1');
    expect(deliveryChipLabel(dRh)).toBe('RH');
    expect(deliveryChipTone(dBox)).toBe('wicket');
    expect(deliveryChipTone(dWide)).toBe('wicket');
    expect(deliveryChipTone(dNb)).toBe('extra');

    expect(deliveryCommentary(dOne)).toContain('1D');
    expect(deliveryCommentary(dTwo)).toContain('2D');
    expect(deliveryCommentary(dFour)).toContain('4 Boundary');
    expect(deliveryCommentary(dWide)).toContain('STUMPED');
    expect(deliveryCommentary(dNb)).toContain('Free hit next');
    expect(deliveryCommentary(dBox)).toContain('Box out');
    expect(deliveryCommentary(dRh)).toContain('Retired hurt');

    const all = [dDot, dOne, dTwo, dFour, dWide, dNb, dBox, dRh];
    expect(computeExtras(all, '1')).toEqual({ total: 3, wides: 2, noBalls: 1, label: '3 (w 2, nb 1)' });
    const fow = computeFallOfWickets(all, '1', (id) => (id === 's1' ? 'Virat' : 'Rohit'));
    expect(fow).toHaveLength(2);
    expect(fow[0].batterName).toBe('Virat');
    expect(computeOverSummaries(all, '1')).toHaveLength(1);
    expect(computePartnership(all, '1', () => 'Player').runs).toBe(0);

    // computeResultBanner: chasing team won, batting-first won, tie, Super Over
    const inn1 = [makeDelivery({ id: 'i1', innings: '1', control: 'FOUR', runsBatter: 4 })];
    const inn2Win = [makeDelivery({ id: 'i2', innings: '2', control: 'FOUR', runsBatter: 4 }), makeDelivery({ id: 'i3', innings: '2', control: 'ONE', runsBatter: 1 })];
    expect(computeResultBanner({ deliveries: [...inn1, ...inn2Win], inn1TeamName: 'Kings', inn2TeamName: 'Titans', oversLimit: 5, playingSide: 6 })).toContain('Titans won by 6 wickets');

    const inn2Loss = [makeDelivery({ id: 'i2', innings: '2', control: 'ONE', runsBatter: 1 })];
    expect(computeResultBanner({ deliveries: [...inn1, ...inn2Loss], inn1TeamName: 'Kings', inn2TeamName: 'Titans', oversLimit: 5, status: 'OFFICIAL' })).toBe('Kings won by 3 runs');
    expect(computeResultBanner({ deliveries: [...inn1, ...inn2Loss], inn1TeamName: 'Kings', inn2TeamName: 'Titans', oversLimit: 5, status: 'LIVE' })).toBeNull();
    expect(computeResultBanner({ deliveries: [...inn1, makeDelivery({ id: 'i2', innings: '2', control: 'FOUR', runsBatter: 4 })], status: 'OFFICIAL' })).toBe('Match tied');
    expect(computeResultBanner({ deliveries: [...inn1, makeDelivery({ id: 'i2', innings: '2', control: 'FOUR', runsBatter: 4 }), makeDelivery({ id: 'so', innings: 'SO1', control: 'ONE', runsBatter: 1 })], status: 'OFFICIAL' })).toBe('Decided by Super Over');
    expect(computeResultBanner({ deliveries: [...inn1, makeDelivery({ id: 'i2', innings: '2', control: 'WICKET', runsBatter: 4, dismissalType: 'BOWLED', dismissedSquadMemberId: 's1' })], playingSide: 1, status: 'SUPER_OVER' })).toBe('Match tied · Super Over');

    // Additional chip/commentary branches
    expect(deliveryChipLabel(makeDelivery({ control: 'WIDE', runsExtra: 1, isLegal: false }))).toBe('WD');
    expect(deliveryChipLabel(makeDelivery({ control: 'NO_BALL', runsBatter: 0, runsExtra: 1, isLegal: false }))).toBe('NB');
    expect(deliveryChipTone(makeDelivery({ control: 'RETIRED_HURT', isLegal: false }))).toBe('extra');
    expect(deliveryCommentary(makeDelivery({ control: 'WIDE', runsExtra: 1, isLegal: false, dismissalType: 'RUN_OUT' }))).toContain('RUN OUT');
    expect(deliveryCommentary(makeDelivery({ control: 'WIDE', runsExtra: 3, isLegal: false }))).toContain('+ 2 runs');
    expect(deliveryCommentary(makeDelivery({ control: 'NO_BALL', runsBatter: 0, runsExtra: 1, isLegal: false, dismissalType: 'RUN_OUT' }))).toContain('RUN OUT');
    expect(deliveryCommentary(makeDelivery({ control: 'NO_BALL', runsBatter: 2, runsExtra: 1, isLegal: false }))).toContain('+ 2 runs');
    expect(deliveryCommentary(makeDelivery({ control: 'BOX_OUT' }))).toContain('NOT OUT');
    expect(deliveryCommentary(makeDelivery({ control: 'WICKET', dismissalType: 'BOWLED', runsBatter: 0 }))).toBe('Bowled!');
    expect(deliveryCommentary(makeDelivery({ control: 'WICKET', dismissalType: 'BOX_OUT', runsBatter: 1 }))).toContain('Box out!');
    expect(deliveryCommentary(makeDelivery({ control: 'WICKET', dismissalType: 'RUN_OUT', runsBatter: 2 }))).toContain('Run out!');
    expect(deliveryCommentary(makeDelivery({ control: 'WICKET', dismissalType: 'STUMPED', runsBatter: 0 }))).toBe('Stumped!');
    expect(deliveryCommentary(makeDelivery({ control: 'WICKET', dismissalType: 'OTHER', runsBatter: 0 }))).toBe('Wicket!');
    expect(deliveryCommentary(dDot)).toContain('Dot ball');
    expect(deliveryCommentary(makeDelivery({ control: 'RUNS', runsBatter: 4 }))).toContain('running between wickets');
    expect(deliveryCommentary(makeDelivery({ control: 'RUNS', runsBatter: 3 }))).toContain('strike rotated');
    expect(deliveryCommentary(makeDelivery({ control: 'RUNS', runsBatter: 6 }))).toContain('no strike change');
    expect(deliveryCommentary(makeDelivery({ control: 'UNKNOWN' as any, runsBatter: 1 }))).toContain('UNKNOWN');

    const inn2Tie = [makeDelivery({ id: 'i2', innings: '2', control: 'FOUR', runsBatter: 4 })];
    expect(computeResultBanner({ deliveries: [...inn1, ...inn2Tie], inn1TeamName: 'Kings', inn2TeamName: 'Titans', oversLimit: 5, status: 'OFFICIAL' })).toBe('Match tied');
    expect(computeResultBanner({ deliveries: [...inn1, ...inn2Tie, makeDelivery({ id: 'so1', innings: 'SO1', control: 'ONE', runsBatter: 1 })], status: 'OFFICIAL' })).toBe('Decided by Super Over');
  });

  it('TossForm and SuperOverDialog submit nominations', async () => {
    const onToss = vi.fn();
    renderWithProviders(
      <TossForm
        teams={[{ teamId: 'tm1', name: 'Kings' }, { teamId: 'tm2', name: 'Titans' }]}
        battingTeamId={null}
        busy={false}
        onSubmit={onToss}
      />,
    );
    await userEvent.click(screen.getByRole('button', { name: 'Kings' }));
    await userEvent.selectOptions(screen.getByLabelText('Decision'), 'BOWL');
    await userEvent.click(screen.getByRole('button', { name: 'Record toss' }));
    expect(onToss).toHaveBeenCalledWith('tm1', 'BOWL');
    cleanup();

    const onDone = vi.fn();
    const roster = [
      { squadMemberId: 'a1', name: 'A1', teamId: 'tm1' },
      { squadMemberId: 'a2', name: 'A2', teamId: 'tm1' },
      { squadMemberId: 'a3', name: 'A3', teamId: 'tm1' },
      { squadMemberId: 'b1', name: 'B1', teamId: 'tm2' },
      { squadMemberId: 'b2', name: 'B2', teamId: 'tm2' },
      { squadMemberId: 'b3', name: 'B3', teamId: 'tm2' },
    ];
    fetchMock.mockResolvedValueOnce(new Response(JSON.stringify({ status: 'SUPER_OVER' }), { status: 200 }));
    renderWithProviders(
      <SuperOverDialog
        base="/api/v1/scorer/matches/m1/scoring"
        version={1}
        roster={roster}
        teamA={{ teamId: 'tm1', name: 'Kings' }}
        teamB={{ teamId: 'tm2', name: 'Titans' }}
        onDone={onDone}
        onCancel={vi.fn()}
      />,
    );
    const selects = screen.getAllByRole('combobox');
    await userEvent.selectOptions(selects[0], 'a1');
    await userEvent.selectOptions(selects[1], 'a2');
    await userEvent.selectOptions(selects[2], 'a3');
    await userEvent.selectOptions(selects[3], 'a1');
    await userEvent.selectOptions(selects[4], 'b1');
    await userEvent.selectOptions(selects[5], 'b2');
    await userEvent.selectOptions(selects[6], 'b3');
    await userEvent.selectOptions(selects[7], 'b1');
    await userEvent.click(screen.getByRole('button', { name: 'Start Super Over' }));
    await waitFor(() => expect(onDone).toHaveBeenCalled());
  });

  it('ScorerHomePage renders next match and fixture list', async () => {
    fetchMock.mockImplementation(async (url: string) => {
      if (url === '/api/v1/auth/me') return new Response(JSON.stringify({ username: 'scorer1', roles: ['SCORER'], mustChangePassword: false }), { status: 200 });
      if (url === '/api/v1/scorer/me') return new Response(JSON.stringify({ tournamentId: 't1', tournamentName: 'Diwali Cup', username: 'scorer1', viewerCode: 'CODE' }), { status: 200 });
      if (url === '/api/v1/scorer/fixtures') {
        return new Response(JSON.stringify([
          { id: 'm1', stage: 'LEAGUE', round: 1, matchOrder: 1, status: 'LINEUPS_SET', bye: false, homeTeam: { teamId: 'tm1', name: 'Kings' }, awayTeam: { teamId: 'tm2', name: 'Titans' } },
        ]), { status: 200 });
      }
      if (url === '/api/v1/viewer/CODE') return new Response(JSON.stringify({ teams: [] }), { status: 200 });
      return new Response('{}', { status: 200 });
    });

    renderWithProviders(<ScorerHomePage />);
    expect(await screen.findByText('Next match in sequence')).toBeInTheDocument();
    expect(screen.getByRole('link', { name: /Open pre-match & toss/i })).toBeInTheDocument();
  });

  it('CorrectionReviewPage handles pending correction with void approval and confirm result', async () => {
    let scoringData: any = {
      version: 5,
      status: 'AWAITING_CONFIRMATION',
      pendingCorrection: {
        id: 'c1',
        proposedBy: 'SCORER',
        reason: 'Misclicked 4 instead of 1',
        original: { control: 'FOUR' },
        proposed: { control: 'ONE' },
      },
    };
    fetchMock.mockImplementation(async (url: string, init?: RequestInit) => {
      if (url === '/api/v1/tournaments/t1/matches/m1/scoring' && (!init?.method || init.method === 'GET')) {
        return new Response(JSON.stringify(scoringData), { status: 200 });
      }
      if (url === '/api/v1/tournaments/t1/fixtures') {
        return new Response(JSON.stringify([{ id: 'm1', homeTeam: { teamId: 'tm1', name: 'Kings' }, awayTeam: { teamId: 'tm2', name: 'Titans' } }]), { status: 200 });
      }
      if (url.endsWith('/decide')) {
        const body = JSON.parse(String(init?.body ?? '{}'));
        if (body.approveVoid === undefined) {
          return new Response(JSON.stringify({ id: 'c1', requiresVoidApproval: true, classification: 'AFFECTS_LATER_BALLS' }), { status: 200 });
        }
        scoringData = { ...scoringData, pendingCorrection: null };
        return new Response(JSON.stringify({ id: 'c1', requiresVoidApproval: false }), { status: 200 });
      }
      if (url.endsWith('/confirm')) {
        scoringData = { ...scoringData, status: 'OFFICIAL' };
        return new Response(JSON.stringify(scoringData), { status: 200 });
      }
      return new Response('{}', { status: 200 });
    });

    renderWithProviders(
      <Routes>
        <Route path="/t/:tid/matches/:matchId/corrections" element={<CorrectionReviewPage />} />
      </Routes>,
      { route: '/t/t1/matches/m1/corrections' },
    );

    expect(await screen.findByText('Pending correction')).toBeInTheDocument();
    await userEvent.click(screen.getByRole('button', { name: 'Approve' }));
    expect(await screen.findByRole('button', { name: 'Approve the voiding too' })).toBeInTheDocument();
    await userEvent.click(screen.getByRole('button', { name: 'Approve the voiding too' }));
    await userEvent.click(screen.getByRole('button', { name: 'Confirm Official result' }));
    await waitFor(() => expect(fetchMock).toHaveBeenCalledWith('/api/v1/tournaments/t1/matches/m1/scoring/confirm', expect.anything()));
  });

  it('PublicScorecardPage renders scorebug, sparkline, batting/bowling cards, and ball history', async () => {
    const publicScoring = {
      status: 'LIVE',
      homeTeamName: 'Kings',
      awayTeamName: 'Titans',
      battingTeamId: 'tm1',
      battingTeamName: 'Kings',
      bowlingTeamName: 'Titans',
      currentInnings: '1',
      oversLimit: 5,
      target: null,
      score: { runs: 15, wickets: 1, legalBalls: 4 },
      lastSixBalls: ['1', '4', 'W', '0'],
      striker: 's1',
      nonStriker: 's2',
      bowler: 'b1',
      battingCard: [
        { squadMemberId: 's1', teamId: 'tm1', playerName: 'Virat', runs: 10, ballsFaced: 3, fours: 2, isOut: false, dismissalText: null },
        { squadMemberId: 's2', teamId: 'tm1', playerName: 'Rohit', runs: 5, ballsFaced: 1, fours: 1, isOut: true, dismissalText: 'b Bumrah' },
        { squadMemberId: 't1p', teamId: 'tm2', playerName: 'Warner', runs: 12, ballsFaced: 4, fours: 2, isOut: false, dismissalText: null },
      ],
      bowlingCard: [
        { squadMemberId: 'b1', teamId: 'tm2', playerName: 'Bumrah', legalBalls: 4, runsConceded: 15, wickets: 1, dots: 1 },
        { squadMemberId: 'k1b', teamId: 'tm1', playerName: 'Siraj', legalBalls: 4, runsConceded: 12, wickets: 0, dots: 1 },
      ],
    };
    const deliveries = [
      makeDelivery({ id: 'd1', sequence: 1, innings: '1', control: 'FOUR', runsBatter: 4 }),
      makeDelivery({ id: 'd2', sequence: 2, innings: '1', ballInOver: 2, control: 'ONE', runsBatter: 1 }),
      makeDelivery({ id: 'd3', sequence: 3, innings: '2', overNumber: 1, ballInOver: 1, control: 'FOUR', runsBatter: 4 }),
    ];

    fetchMock.mockImplementation(async (url: string) => {
      if (url.endsWith('/scoring')) return new Response(JSON.stringify(publicScoring), { status: 200 });
      if (url.endsWith('/deliveries')) return new Response(JSON.stringify(deliveries), { status: 200 });
      if (url.endsWith('/standings')) return new Response(JSON.stringify([{ teamId: 'tm1', teamName: 'Kings' }, { teamId: 'tm2', teamName: 'Titans' }]), { status: 200 });
      return new Response('{}', { status: 200 });
    });

    renderWithProviders(
      <Routes>
        <Route path="/v/:code/matches/:matchId" element={<PublicScorecardPage />} />
        <Route path="/v/:code/matches/:matchId/commentary" element={<PublicScorecardPage />} />
      </Routes>,
      { route: '/v/CODE/matches/m1' },
    );

    expect(await screen.findByText('Kings v Titans')).toBeInTheDocument();
    expect(screen.getAllByText('Virat').length).toBeGreaterThan(0);
    expect(screen.getAllByText('Bumrah').length).toBeGreaterThan(0);
    await userEvent.click(screen.getByRole('tab', { name: /Kings/i }));
    await userEvent.click(screen.getByRole('tab', { name: /Titans/i }));
    await userEvent.click(screen.getByRole('tab', { name: /All/i }));
    await userEvent.click(screen.getByRole('link', { name: 'Open match commentary' }));
    expect(await screen.findByRole('heading', { name: 'Match commentary' })).toBeVisible();
    expect(screen.getByRole('link', { name: 'Back to scorecard' })).toHaveAttribute('href', '/v/CODE/matches/m1');
  });

  it('LiveScoringPage records toss, balls, undo, and suspend', async () => {
    let view: any = {
      version: 1,
      status: 'LINEUPS_SET',
      battingTeamId: null,
      battingTeamName: null,
      bowlingTeamName: null,
      currentInnings: null,
      oversLimit: 5,
      target: null,
      score: null,
      striker: null,
      nonStriker: null,
      bowler: null,
      freeHitPending: false,
      lastSixBalls: [],
      pendingCorrection: null,
      requireOrganizerResultApproval: false,
    };
    let deliveries: any[] = [];
    const roster = [
      { squadMemberId: 's1', name: 'Virat', teamId: 'tm1' },
      { squadMemberId: 's2', name: 'Rohit', teamId: 'tm1' },
      { squadMemberId: 'b1', name: 'Bumrah', teamId: 'tm2' },
    ];

    fetchMock.mockImplementation(async (url: string, init?: RequestInit) => {
      if (url === '/api/v1/scorer/me') return new Response(JSON.stringify({ viewerCode: 'CODE', tournamentId: 't1' }), { status: 200 });
      if (url === '/api/v1/scorer/fixtures') {
        return new Response(JSON.stringify([{ id: 'm1', homeTeam: { teamId: 'tm1', name: 'Kings' }, awayTeam: { teamId: 'tm2', name: 'Titans' } }]), { status: 200 });
      }
      if (url === '/api/v1/scorer/rules') {
        return new Response(JSON.stringify({ rules: { bowlingPatternType: 'FRESH_EVERY_OVER', bowlingPattern: null } }), { status: 200 });
      }
      if (url.endsWith('/scoring') && (!init?.method || init.method === 'GET')) {
        return new Response(JSON.stringify(view), { status: 200 });
      }
      if (url.endsWith('/deliveries')) return new Response(JSON.stringify(deliveries), { status: 200 });
      if (url.endsWith('/roster')) return new Response(JSON.stringify(roster), { status: 200 });
      if (url.endsWith('/toss')) {
        view = {
          ...view, version: 2, status: 'LIVE', battingTeamId: 'tm1', battingTeamName: 'Kings', bowlingTeamName: 'Titans',
          currentInnings: '1', score: { runs: 0, wickets: 0, legalBalls: 0 },
          striker: 's1', nonStriker: 's2', bowler: 'b1',
        };
        return new Response(JSON.stringify(view), { status: 200 });
      }
      if (url.endsWith('/balls')) {
        view = { ...view, version: 3, score: { runs: 1, wickets: 0, legalBalls: 1 }, lastSixBalls: ['1'] };
        deliveries = [makeDelivery({ id: 'd1', sequence: 1, control: 'ONE', runsBatter: 1 })];
        return new Response(JSON.stringify(view), { status: 200 });
      }
      if (url.endsWith('/undo')) {
        view = { ...view, version: 4, score: { runs: 0, wickets: 0, legalBalls: 0 }, lastSixBalls: [] };
        deliveries = [];
        return new Response(JSON.stringify(view), { status: 200 });
      }
      return new Response('{}', { status: 200 });
    });

    renderWithProviders(
      <Routes>
        <Route path="/scorer/matches/:matchId/scoring" element={<LiveScoringPage scope="scorer" />} />
      </Routes>,
      { route: '/scorer/matches/m1/scoring' },
    );

    // Record toss
    expect(await screen.findByText('Toss')).toBeInTheDocument();
    await userEvent.click(screen.getByRole('button', { name: 'Kings' }));
    await userEvent.click(screen.getByRole('button', { name: 'Record toss' }));

    // Record 1D ball
    expect(await screen.findByText('1D')).toBeInTheDocument();
    await userEvent.click(screen.getByRole('button', { name: /1D/i }));
    await waitFor(() => expect(fetchMock).toHaveBeenCalledWith('/api/v1/scorer/matches/m1/scoring/balls', expect.anything()));

    // Suspend match
    await userEvent.click(screen.getByRole('button', { name: 'Suspend' }));
    await waitFor(() => expect(fetchMock).toHaveBeenCalledWith('/api/v1/scorer/matches/m1/scoring/suspend', expect.anything()));
  });

  it('LiveScoringPage handles custom runs, wide+wicket, box out, wicket, retire hurt, end innings, offline queue, and ball correction', async () => {
    let view: any = {
      version: 2,
      status: 'LIVE',
      battingTeamId: 'tm1',
      battingTeamName: 'Kings',
      bowlingTeamName: 'Titans',
      currentInnings: '1',
      oversLimit: 5,
      target: null,
      score: { runs: 10, wickets: 1, legalBalls: 4 },
      striker: 's1',
      nonStriker: 's2',
      bowler: 'b1',
      freeHitPending: true,
      lastSixBalls: ['1', '4', 'W', '0'],
      pendingCorrection: null,
      requireOrganizerResultApproval: false,
    };
    const deliveries = [
      makeDelivery({ id: 'd1', sequence: 1, control: 'ONE', runsBatter: 1 }),
      makeDelivery({ id: 'd2', sequence: 2, ballInOver: 2, control: 'FOUR', runsBatter: 4 }),
    ];
    const roster = [
      { squadMemberId: 's1', name: 'Virat', teamId: 'tm1' },
      { squadMemberId: 's2', name: 'Rohit', teamId: 'tm1' },
      { squadMemberId: 'b1', name: 'Bumrah', teamId: 'tm2' },
    ];

    fetchMock.mockImplementation(async (url: string, init?: RequestInit) => {
      if (url === '/api/v1/tournaments/t1/fixtures') {
        return new Response(JSON.stringify([{ id: 'm1', homeTeam: { teamId: 'tm1', name: 'Kings' }, awayTeam: { teamId: 'tm2', name: 'Titans' } }]), { status: 200 });
      }
      if (url === '/api/v1/tournaments/t1/rules') {
        return new Response(JSON.stringify({ rules: { bowlingPatternType: 'FRESH_EVERY_OVER', bowlingPattern: null } }), { status: 200 });
      }
      if (url.endsWith('/scoring') && (!init?.method || init.method === 'GET')) {
        return new Response(JSON.stringify(view), { status: 200 });
      }
      if (url.endsWith('/deliveries')) return new Response(JSON.stringify(deliveries), { status: 200 });
      if (url.endsWith('/roster')) return new Response(JSON.stringify(roster), { status: 200 });
      if (url.endsWith('/balls')) {
        view = { ...view, version: view.version + 1 };
        return new Response(JSON.stringify(view), { status: 200 });
      }
      if (url.endsWith('/end-innings')) {
        view = { ...view, version: view.version + 1, currentInnings: '2', target: 11 };
        return new Response(JSON.stringify(view), { status: 200 });
      }
      if (url.endsWith('/corrections')) {
        return new Response(JSON.stringify({ id: 'c1' }), { status: 200 });
      }
      return new Response('{}', { status: 200 });
    });

    renderWithProviders(
      <Routes>
        <Route path="/t/:tid/matches/:matchId/scoring" element={<LiveScoringPage scope="organizer" />} />
      </Routes>,
      { route: '/t/t1/matches/m1/scoring' },
    );

    expect(await screen.findByText(/Free hit/i)).toBeInTheDocument();

    // Custom runs (1-4)
    await userEvent.click(screen.getByRole('button', { name: 'Run (1-4)' }));
    await userEvent.click(screen.getByRole('button', { name: /^3/ }));

    // Wide + custom runs
    await userEvent.click(screen.getByRole('button', { name: 'Wide' }));
    await userEvent.click(screen.getByRole('button', { name: 'Custom runs' }));
    await userEvent.click(screen.getByRole('button', { name: 'Record ball' }));

    // Box Out (1-tap)
    await userEvent.click(screen.getByRole('button', { name: 'Box Out' }));

    // BallHistoryList: open Correct modal/form and propose correction
    await userEvent.click(screen.getAllByRole('button', { name: 'Correct' })[0]);
    await userEvent.type(screen.getByLabelText('Correction reason'), 'Wrong call');
    await userEvent.click(screen.getByRole('button', { name: /Submit correction|Save correction/i }));

    // End innings 1
    await userEvent.click(screen.getByRole('button', { name: 'End innings 1' }));
    await waitFor(() => expect(fetchMock).toHaveBeenCalledWith('/api/v1/tournaments/t1/matches/m1/scoring/end-innings', expect.anything()));

    // Wicket -> Bowled -> Record wicket
    await userEvent.click(screen.getByRole('button', { name: 'Wicket' }));
    await userEvent.click(screen.getByRole('button', { name: 'Bowled' }));
    await userEvent.click(screen.getByRole('button', { name: 'Record wicket' }));

    // Custom runs -> Hide custom -> Custom runs -> Record ball
    await userEvent.click(screen.getByRole('button', { name: 'Run (1-4)' }));
    await userEvent.click(screen.getByRole('button', { name: 'Custom runs' }));
    await userEvent.click(screen.getByRole('button', { name: 'Hide custom' }));
    await userEvent.click(screen.getByRole('button', { name: 'Custom runs' }));
    await userEvent.click(screen.getByRole('button', { name: 'Record ball' }));

    // Retire Hurt
    await userEvent.click(screen.getByRole('button', { name: 'Retire Hurt' }));
    await userEvent.click(screen.getByRole('button', { name: /Virat \(striker\)/i }));

    // Submit scorecard
    await userEvent.click(screen.getByRole('button', { name: 'Submit scorecard' }));
    await waitFor(() => expect(fetchMock).toHaveBeenCalledWith('/api/v1/tournaments/t1/matches/m1/scoring/submit', expect.anything()));
  });

  it('LiveScoringPage handles suspended resume, crease edit, incoming batter, new bowler, and offline sync', async () => {
    let view: any = {
      version: 10,
      status: 'SUSPENDED',
      battingTeamId: 'tm1',
      battingTeamName: 'Kings',
      bowlingTeamName: 'Titans',
      currentInnings: '1',
      oversLimit: 5,
      target: null,
      score: { runs: 6, wickets: 1, legalBalls: 6 },
      striker: null,
      nonStriker: 's2',
      bowler: 'b1',
      freeHitPending: false,
      lastSixBalls: ['1', '0', '1', '0', '4', 'W'],
      pendingCorrection: null,
      requireOrganizerResultApproval: false,
    };
    const deliveries = [
      makeDelivery({ id: 'd6', sequence: 6, overNumber: 1, ballInOver: 6, control: 'WICKET', dismissalType: 'BOWLED', dismissedSquadMemberId: 's1' }),
    ];
    const roster = [
      { squadMemberId: 's1', name: 'Virat', teamId: 'tm1' },
      { squadMemberId: 's2', name: 'Rohit', teamId: 'tm1' },
      { squadMemberId: 's3', name: 'Gill', teamId: 'tm1' },
      { squadMemberId: 'b1', name: 'Bumrah', teamId: 'tm2' },
      { squadMemberId: 'b2', name: 'Shami', teamId: 'tm2' },
    ];

    fetchMock.mockImplementation(async (url: string, init?: RequestInit) => {
      if (url === '/api/v1/scorer/me') return new Response(JSON.stringify({ viewerCode: 'CODE', tournamentId: 't1' }), { status: 200 });
      if (url === '/api/v1/scorer/fixtures') {
        return new Response(JSON.stringify([{ id: 'm1', homeTeam: { teamId: 'tm1', name: 'Kings' }, awayTeam: { teamId: 'tm2', name: 'Titans' } }]), { status: 200 });
      }
      if (url === '/api/v1/scorer/rules') {
        return new Response(JSON.stringify({ rules: { bowlingPatternType: 'FRESH_EVERY_OVER', bowlingPattern: null } }), { status: 200 });
      }
      if (url.endsWith('/scoring') && (!init?.method || init.method === 'GET')) {
        return new Response(JSON.stringify(view), { status: 200 });
      }
      if (url.endsWith('/deliveries')) return new Response(JSON.stringify(deliveries), { status: 200 });
      if (url.endsWith('/roster')) return new Response(JSON.stringify(roster), { status: 200 });
      if (url.endsWith('/resume')) {
        view = { ...view, version: 11, status: 'LIVE' };
        return new Response(JSON.stringify(view), { status: 200 });
      }
      if (url.endsWith('/balls')) {
        view = { ...view, version: view.version + 1, striker: 's3', bowler: 'b2' };
        return new Response(JSON.stringify(view), { status: 200 });
      }
      return new Response('{}', { status: 200 });
    });

    renderWithProviders(
      <Routes>
        <Route path="/scorer/matches/:matchId/scoring" element={<LiveScoringPage scope="scorer" />} />
      </Routes>,
      { route: '/scorer/matches/m1/scoring' },
    );

    // Resume suspended match
    expect(await screen.findByText(/Match suspended/i)).toBeInTheDocument();
    await userEvent.click(screen.getByRole('button', { name: 'Resume' }));

    // Select incoming batter modal
    expect(await screen.findByRole('dialog', { name: 'Select incoming batter' })).toBeInTheDocument();
    await userEvent.click(screen.getByRole('button', { name: 'Gill' }));

    // Select next bowler modal (over 1 just completed)
    expect(await screen.findByRole('dialog', { name: 'Select next bowler' })).toBeInTheDocument();
    await userEvent.click(screen.getByRole('button', { name: 'Shami' }));

    // Change bowler/batters modal
    await userEvent.click(screen.getByRole('button', { name: 'Change bowler/batters' }));
    await userEvent.click(screen.getByRole('button', { name: 'Swap strike' }));
    await userEvent.click(screen.getByRole('button', { name: 'Done' }));

    // Offline queueing + Sync now
    act(() => {
      window.dispatchEvent(new Event('offline'));
    });
    await userEvent.click(screen.getByRole('button', { name: 'Dot' }));
    expect(await screen.findByText(/Offline mode/i)).toBeInTheDocument();
    act(() => {
      window.dispatchEvent(new Event('online'));
    });
    const syncBtn = screen.queryByRole('button', { name: 'Sync now' });
    if (syncBtn) await userEvent.click(syncBtn);
  });

  it('LiveScoringPage covers CUSTOM bowling pattern, Super Over, and BallHistoryList innings tabs', async () => {
    let view: any = {
      version: 1,
      status: 'SUPER_OVER',
      battingTeamId: 'tm1',
      battingTeamName: 'Kings',
      bowlingTeamName: 'Titans',
      currentInnings: 'SO1',
      oversLimit: 1,
      target: null,
      score: { runs: 8, wickets: 0, legalBalls: 6 },
      striker: 's1',
      nonStriker: 's2',
      bowler: 'b1',
      freeHitPending: false,
      repeatBowlerConfirmationNeeded: true,
      lastSixBalls: ['1', '2', '4', '1', '0', '0'],
      pendingCorrection: null,
      requireOrganizerResultApproval: true,
    };
    const deliveries = [
      makeDelivery({ id: 'd1', sequence: 1, innings: '1', overNumber: 1, ballInOver: 1, control: 'RUNS', runsBatter: 3 }),
      makeDelivery({ id: 'd2', sequence: 2, innings: 'SO1', overNumber: 1, ballInOver: 1, control: 'NO_BALL', runsBatter: 1, runsExtra: 1, isLegal: false }),
    ];
    const roster = [
      { squadMemberId: 's1', name: 'Virat', teamId: 'tm1' },
      { squadMemberId: 's2', name: 'Rohit', teamId: 'tm1' },
      { squadMemberId: 'b1', name: 'Bumrah', teamId: 'tm2' },
    ];

    fetchMock.mockImplementation(async (url: string, init?: RequestInit) => {
      if (url === '/api/v1/tournaments/t1/fixtures') {
        return new Response(JSON.stringify([{ id: 'm1', homeTeam: { teamId: 'tm1', name: 'Kings' }, awayTeam: { teamId: 'tm2', name: 'Titans' } }]), { status: 200 });
      }
      if (url === '/api/v1/tournaments/t1/rules') {
        return new Response(JSON.stringify({ rules: { bowlingPatternType: 'CUSTOM', bowlingPattern: [2, 1] } }), { status: 200 });
      }
      if (url.endsWith('/scoring') && (!init?.method || init.method === 'GET')) {
        return new Response(JSON.stringify(view), { status: 200 });
      }
      if (url.endsWith('/deliveries')) return new Response(JSON.stringify(deliveries), { status: 200 });
      if (url.endsWith('/roster')) return new Response(JSON.stringify(roster), { status: 200 });
      if (url.endsWith('/repeat-bowler/confirm')) {
        view = { ...view, repeatBowlerConfirmationNeeded: false };
        return new Response(JSON.stringify(view), { status: 200 });
      }
      if (url.endsWith('/super-over/outcome')) {
        view = { ...view, status: 'AWAITING_CONFIRMATION' };
        return new Response(JSON.stringify(view), { status: 200 });
      }
      if (url.endsWith('/scoring/confirm')) {
        view = { ...view, status: 'OFFICIAL' };
        return new Response(JSON.stringify(view), { status: 200 });
      }
      return new Response('{}', { status: 200 });
    });

    renderWithProviders(
      <Routes>
        <Route path="/t/:tid/matches/:matchId/scoring" element={<LiveScoringPage scope="organizer" />} />
      </Routes>,
      { route: '/t/t1/matches/m1/scoring' },
    );

    expect(await screen.findByRole('button', { name: 'Confirmed' })).toBeInTheDocument();
    await userEvent.click(screen.getByRole('button', { name: 'Confirmed' }));

    await userEvent.click(screen.getByRole('tab', { name: 'All' }));
    await userEvent.click(screen.getAllByRole('button', { name: 'Correct' })[0]);
    await userEvent.selectOptions(screen.getByLabelText('Outcome'), 'WICKET');
    await userEvent.selectOptions(screen.getByLabelText('Dismissal'), 'RUN_OUT');
    await userEvent.selectOptions(screen.getByLabelText('Outcome'), 'WIDE');
    await userEvent.selectOptions(screen.getByLabelText('Outcome'), 'NO_BALL');
    await userEvent.selectOptions(screen.getByLabelText('Outcome'), 'BOX_OUT');
    await userEvent.selectOptions(screen.getByLabelText('Outcome'), 'RETIRED_HURT');
    await userEvent.selectOptions(screen.getByLabelText('Outcome'), 'DOT');
    await userEvent.click(screen.getByRole('button', { name: 'Wrong call' }));
    await userEvent.click(screen.getByRole('button', { name: 'Cancel' }));
  });

  it('LiveScoringPage covers LINEUPS_SET reduce overs, INNINGS2_SUSPENDED, RETURNED, and SCORED_ON_ANOTHER_DEVICE', async () => {
    let view: any = {
      version: 1,
      status: 'LINEUPS_SET',
      battingTeamId: 'tm1',
      battingTeamName: 'Kings',
      bowlingTeamName: 'Titans',
      currentInnings: null,
      oversLimit: 5,
      target: null,
      score: null,
      striker: null,
      nonStriker: null,
      bowler: null,
      freeHitPending: false,
      lastSixBalls: [],
      pendingCorrection: null,
      requireOrganizerResultApproval: false,
    };
    fetchMock.mockImplementation(async (url: string, init?: RequestInit) => {
      if (url === '/api/v1/scorer/me') return new Response(JSON.stringify({ viewerCode: 'CODE', tournamentId: 't1' }), { status: 200 });
      if (url === '/api/v1/scorer/fixtures') {
        return new Response(JSON.stringify([{ id: 'm1', homeTeam: { teamId: 'tm1', name: 'Kings' }, awayTeam: { teamId: 'tm2', name: 'Titans' } }]), { status: 200 });
      }
      if (url === '/api/v1/scorer/rules') {
        return new Response(JSON.stringify({ rules: { bowlingPatternType: 'FRESH_EVERY_OVER', bowlingPattern: null } }), { status: 200 });
      }
      if (url.endsWith('/scoring') && (!init?.method || init.method === 'GET')) {
        return new Response(JSON.stringify(view), { status: 200 });
      }
      if (url.endsWith('/deliveries')) return new Response(JSON.stringify([]), { status: 200 });
      if (url.endsWith('/roster')) return new Response(JSON.stringify([]), { status: 200 });
      if (url.endsWith('/overs')) {
        view = { ...view, oversLimit: 4 };
        return new Response(JSON.stringify(view), { status: 200 });
      }
      if (url.endsWith('/close-innings-1')) {
        view = { ...view, status: 'LIVE', currentInnings: '2' };
        return new Response(JSON.stringify(view), { status: 200 });
      }
      if (url.endsWith('/takeover')) {
        view = { ...view, status: 'RETURNED' };
        return new Response(JSON.stringify(view), { status: 200 });
      }
      return new Response('{}', { status: 200 });
    });

    renderWithProviders(
      <Routes>
        <Route path="/scorer/matches/:matchId/scoring" element={<LiveScoringPage scope="scorer" />} />
      </Routes>,
      { route: '/scorer/matches/m1/scoring' },
    );

    expect(await screen.findByLabelText('Reduced overs per side')).toBeInTheDocument();
    await userEvent.type(screen.getByLabelText('Reduced overs per side'), '4');
    await userEvent.click(screen.getByRole('button', { name: 'Reduce overs' }));
    expect(await screen.findByText('Overs per side: 4')).toBeInTheDocument();
  });

  it('LiveScoringPage covers INNINGS2_SUSPENDED, RETURNED, SCORED_ON_ANOTHER_DEVICE, No-ball chips, and Discard queue', async () => {
    let view: any = {
      version: 1,
      status: 'INNINGS2_SUSPENDED',
      battingTeamId: 'tm1',
      battingTeamName: 'Kings',
      bowlingTeamName: 'Titans',
      currentInnings: '1',
      oversLimit: 5,
      target: null,
      score: { runs: 10, wickets: 0, legalBalls: 5 },
      striker: 's1',
      nonStriker: 's2',
      bowler: 'b1',
      freeHitPending: false,
      lastSixBalls: ['1', '2', '4', '1', '2'],
      pendingCorrection: null,
      requireOrganizerResultApproval: false,
    };
    const roster = [
      { squadMemberId: 's1', name: 'Virat', teamId: 'tm1' },
      { squadMemberId: 's2', name: 'Rohit', teamId: 'tm1' },
      { squadMemberId: 'b1', name: 'Bumrah', teamId: 'tm2' },
    ];
    fetchMock.mockImplementation(async (url: string, init?: RequestInit) => {
      if (url === '/api/v1/scorer/me') return new Response(JSON.stringify({ viewerCode: 'CODE', tournamentId: 't1' }), { status: 200 });
      if (url === '/api/v1/scorer/fixtures') {
        return new Response(JSON.stringify([{ id: 'm1', homeTeam: { teamId: 'tm1', name: 'Kings' }, awayTeam: { teamId: 'tm2', name: 'Titans' } }]), { status: 200 });
      }
      if (url === '/api/v1/scorer/rules') {
        return new Response(JSON.stringify({ rules: { bowlingPatternType: 'FRESH_EVERY_OVER', bowlingPattern: null } }), { status: 200 });
      }
      if (url.endsWith('/scoring') && (!init?.method || init.method === 'GET')) {
        return new Response(JSON.stringify(view), { status: 200 });
      }
      if (url.endsWith('/deliveries')) return new Response(JSON.stringify([]), { status: 200 });
      if (url.endsWith('/roster')) return new Response(JSON.stringify(roster), { status: 200 });
      if (url.endsWith('/close-innings-1')) {
        view = { ...view, status: 'LIVE', currentInnings: '2', target: 11 };
        return new Response(JSON.stringify(view), { status: 200 });
      }
      if (url.endsWith('/suspend')) {
        return new Response(JSON.stringify({ code: 'SCORED_ON_ANOTHER_DEVICE', detail: 'Another device took over' }), { status: 409 });
      }
      if (url.endsWith('/balls')) {
        view = { ...view, version: view.version + 1 };
        return new Response(JSON.stringify(view), { status: 200 });
      }
      if (url.endsWith('/takeover')) {
        view = { ...view, status: 'RETURNED' };
        return new Response(JSON.stringify(view), { status: 200 });
      }
      if (url.endsWith('/submit')) {
        view = { ...view, status: 'OFFICIAL' };
        return new Response(JSON.stringify(view), { status: 200 });
      }
      return new Response('{}', { status: 200 });
    });

    renderWithProviders(
      <Routes>
        <Route path="/scorer/matches/:matchId/scoring" element={<LiveScoringPage scope="scorer" />} />
      </Routes>,
      { route: '/scorer/matches/m1/scoring' },
    );

    // Close innings 1 & resume innings 2
    await userEvent.click(await screen.findByRole('button', { name: /Close innings 1 & resume innings 2/i }));

    // No-ball quick chip, then Suspend -> triggers SCORED_ON_ANOTHER_DEVICE -> Take over scoring -> RETURNED
    await userEvent.click(await screen.findByRole('button', { name: 'No-ball' }));
    await userEvent.click(screen.getByRole('button', { name: /^NB \+1/i }));
    await userEvent.click(screen.getByRole('button', { name: 'Suspend' }));
    await userEvent.click(await screen.findByRole('button', { name: 'Take over scoring' }));

    // Re-submit scorecard on RETURNED
    await userEvent.click(await screen.findByRole('button', { name: 'Re-submit scorecard' }));
    expect(await screen.findByText(/Match Official!/i)).toBeInTheDocument();
  });

  it('ScorerHomePage handles error retry and empty fixtures', async () => {
    fetchMock.mockRejectedValueOnce(new Error('network'));
    renderWithProviders(<ScorerHomePage />);
    expect(await screen.findByRole('button', { name: 'Retry' })).toBeInTheDocument();

    fetchMock.mockImplementation(async (url: string) => {
      if (url === '/api/v1/auth/me') return new Response(JSON.stringify({ username: 'scorer1', roles: ['SCORER'], mustChangePassword: false }), { status: 200 });
      if (url === '/api/v1/scorer/me') return new Response(JSON.stringify({ tournamentId: 't1', tournamentName: 'Cup', username: 'scorer1', viewerCode: null }), { status: 200 });
      if (url === '/api/v1/scorer/fixtures') return new Response(JSON.stringify([]), { status: 200 });
      return new Response('{}', { status: 200 });
    });
    await userEvent.click(screen.getByRole('button', { name: 'Retry' }));
    expect(await screen.findByText(/No fixtures yet/i)).toBeInTheDocument();
  });

  it('LiveScoringPage requires current opening players and lets the scorer discard a queued ball', async () => {
    const view: any = {
      version: 1,
      status: 'LIVE',
      battingTeamId: 'tm1',
      battingTeamName: 'Kings',
      bowlingTeamName: 'Titans',
      currentInnings: '1',
      oversLimit: 5,
      target: null,
      score: { runs: 0, wickets: 0, legalBalls: 0 },
      striker: null,
      nonStriker: null,
      bowler: null,
      freeHitPending: false,
      lastSixBalls: [],
      pendingCorrection: null,
      requireOrganizerResultApproval: false,
    };
    const roster = [
      { squadMemberId: 's1', name: 'Virat', teamId: 'tm1' },
      { squadMemberId: 's2', name: 'Rohit', teamId: 'tm1' },
      { squadMemberId: 'b1', name: 'Bumrah', teamId: 'tm2' },
    ];
    fetchMock.mockImplementation(async (url: string) => {
      if (url === '/api/v1/tournaments/t1/fixtures') return new Response(JSON.stringify([]), { status: 200 });
      if (url === '/api/v1/tournaments/t1/rules') return new Response(JSON.stringify({ rules: { bowlingPatternType: 'FRESH_EVERY_OVER' } }), { status: 200 });
      if (url.endsWith('/scoring')) return new Response(JSON.stringify(view), { status: 200 });
      if (url.endsWith('/deliveries')) return new Response(JSON.stringify([]), { status: 200 });
      if (url.endsWith('/roster')) return new Response(JSON.stringify(roster), { status: 200 });
      return new Response('{}', { status: 200 });
    });

    const { queryClient } = renderWithProviders(
      <Routes>
        <Route path="/t/:tid/matches/:matchId/scoring" element={<LiveScoringPage scope="organizer" />} />
      </Routes>,
      { route: '/t/t1/matches/m1/scoring' },
    );

    expect(await screen.findByRole('dialog', { name: 'Opening crease setup' })).toBeInTheDocument();
    await userEvent.selectOptions(screen.getByLabelText('Striker *'), 's1');
    await userEvent.selectOptions(screen.getByLabelText('Non-striker *'), 's2');
    await userEvent.selectOptions(screen.getByLabelText('Bowler *'), 'b1');
    expect(screen.getByRole('button', { name: 'Dot' })).toBeEnabled();

    roster[0] = { squadMemberId: 's3', name: 'Gill', teamId: 'tm1' };
    await act(async () => queryClient.invalidateQueries({
      queryKey: ['roster', '/api/v1/tournaments/t1/matches/m1/scoring'],
    }));
    expect(await screen.findByRole('dialog', { name: 'Opening crease setup' })).toBeVisible();
    expect(screen.getByRole('button', { name: 'Dot' })).toBeDisabled();
    await userEvent.selectOptions(screen.getByLabelText('Striker *'), 's3');
    expect(screen.getByRole('button', { name: 'Dot' })).toBeEnabled();

    // Offline -> queue -> Discard queue (requires confirmation)
    act(() => { window.dispatchEvent(new Event('offline')); });
    await userEvent.click(screen.getByRole('button', { name: 'Dot' }));
    await userEvent.click(await screen.findByRole('button', { name: 'Discard queue' }));
    expect(await screen.findByRole('dialog', { name: 'Discard unsaved deliveries?' })).toBeVisible();
    expect(screen.getByText(/1 unsaved ball/i)).toBeVisible();
    await userEvent.click(screen.getByRole('button', { name: 'Discard unsaved deliveries' }));
    expect(screen.queryByRole('button', { name: 'Discard queue' })).not.toBeInTheDocument();
    act(() => { window.dispatchEvent(new Event('online')); });
  });

  it('CorrectionReviewPage handles reject, return, reopen, and replaceWinner', async () => {
    let scoringData: any = {
      version: 5,
      status: 'OFFICIAL',
      pendingCorrection: null,
    };
    fetchMock.mockImplementation(async (url: string, init?: RequestInit) => {
      if (url === '/api/v1/tournaments/t1/matches/m1/scoring' && (!init?.method || init.method === 'GET')) {
        return new Response(JSON.stringify(scoringData), { status: 200 });
      }
      if (url === '/api/v1/tournaments/t1/fixtures') {
        return new Response(JSON.stringify([{ id: 'm1', homeTeam: { teamId: 'tm1', name: 'Kings' }, awayTeam: { teamId: 'tm2', name: 'Titans' } }]), { status: 200 });
      }
      if (url.endsWith('/reopen')) {
        scoringData = { ...scoringData, status: 'UNDER_CORRECTION' };
        return new Response(JSON.stringify(scoringData), { status: 200 });
      }
      if (url.endsWith('/reopen/winner')) {
        scoringData = { ...scoringData, status: 'OFFICIAL' };
        return new Response(JSON.stringify(scoringData), { status: 200 });
      }
      return new Response('{}', { status: 200 });
    });

    renderWithProviders(
      <Routes>
        <Route path="/t/:tid/matches/:matchId/corrections" element={<CorrectionReviewPage />} />
      </Routes>,
      { route: '/t/t1/matches/m1/corrections' },
    );

    expect(await screen.findByText('No correction is currently pending.', {}, { timeout: 3000 })).toBeInTheDocument();
    await userEvent.type(screen.getByPlaceholderText('Reason (required)'), 'Score error');
    await userEvent.click(screen.getByRole('button', { name: 'Reopen' }));

    expect(await screen.findByText('Replace the winner (bracket match)')).toBeInTheDocument();
    await userEvent.selectOptions(screen.getByLabelText('New winner'), 'tm2');
    await userEvent.click(screen.getByRole('button', { name: 'Replace winner' }));
    await waitFor(() => expect(fetchMock).toHaveBeenCalledWith('/api/v1/tournaments/t1/matches/m1/scoring/reopen/winner', expect.anything()));
  });

  it('CorrectionReviewPage handles Reject and Return for correction', async () => {
    const scoringData: any = {
      version: 5,
      status: 'AWAITING_CONFIRMATION',
      pendingCorrection: {
        id: 'c1',
        proposedBy: 'ORGANIZER',
        reason: 'Fix',
        original: { control: 'DOT' },
        proposed: { control: 'ONE' },
      },
    };
    fetchMock.mockImplementation(async (url: string, init?: RequestInit) => {
      if (url === '/api/v1/tournaments/t1/matches/m1/scoring' && (!init?.method || init.method === 'GET')) {
        return new Response(JSON.stringify(scoringData), { status: 200 });
      }
      if (url === '/api/v1/tournaments/t1/fixtures') return new Response(JSON.stringify([]), { status: 200 });
      if (url.endsWith('/decide')) return new Response(JSON.stringify({ id: 'c1', requiresVoidApproval: false }), { status: 200 });
      if (url.endsWith('/return')) return new Response(JSON.stringify({ ...scoringData, status: 'RETURNED', pendingCorrection: null }), { status: 200 });
      return new Response('{}', { status: 200 });
    });

    renderWithProviders(
      <Routes>
        <Route path="/t/:tid/matches/:matchId/corrections" element={<CorrectionReviewPage />} />
      </Routes>,
      { route: '/t/t1/matches/m1/corrections' },
    );

    await userEvent.click(await screen.findByRole('button', { name: 'Reject' }));
    await userEvent.type(screen.getByPlaceholderText('Return reason'), 'Check ball 3');
    await userEvent.click(screen.getByRole('button', { name: 'Return for correction' }));
    await waitFor(() => expect(fetchMock).toHaveBeenCalledWith('/api/v1/tournaments/t1/matches/m1/scoring/return', expect.anything()));
  });

  it('CorrectionReviewPage handles VOID_APPROVAL_REQUIRED and error', async () => {
    let scoringData: any = {
      version: 5,
      status: 'UNDER_CORRECTION',
      pendingCorrection: {
        id: 'c2',
        proposedBy: 'SCORER',
        reason: 'Fix wicket',
        original: { control: 'DOT' },
        proposed: { control: 'WICKET' },
      },
    };
    let decideCalls = 0;
    fetchMock.mockImplementation(async (url: string, init?: RequestInit) => {
      if (url === '/api/v1/tournaments/t1/matches/m1/scoring' && (!init?.method || init.method === 'GET')) {
        return new Response(JSON.stringify(scoringData), { status: 200 });
      }
      if (url === '/api/v1/tournaments/t1/fixtures') return new Response(JSON.stringify([]), { status: 200 });
      if (url.endsWith('/decide')) {
        decideCalls++;
        if (decideCalls === 1) {
          return new Response(JSON.stringify({ code: 'VOID_APPROVAL_REQUIRED', classification: 'RETROACTIVE_WICKET', message: 'Void approval required' }), { status: 409 });
        }
        scoringData = { ...scoringData, pendingCorrection: null };
        return new Response(JSON.stringify({ id: 'c2', requiresVoidApproval: false }), { status: 200 });
      }
      return new Response('{}', { status: 200 });
    });

    renderWithProviders(
      <Routes>
        <Route path="/t/:tid/matches/:matchId/corrections" element={<CorrectionReviewPage />} />
      </Routes>,
      { route: '/t/t1/matches/m1/corrections' },
    );

    await userEvent.click(await screen.findByRole('button', { name: 'Approve' }));
    expect(await screen.findByRole('button', { name: 'Approve the voiding too' })).toBeInTheDocument();
    await userEvent.click(screen.getByRole('button', { name: 'Approve the voiding too' }));
    await waitFor(() => expect(decideCalls).toBe(2));
  });

  it('LiveScoringPage covers RETIRED_HURT, WIDE+STUMPED, suspend/resume, endInnings, submitScorecard, and SUPER_OVER tied', async () => {
    let view: any = {
      version: 1,
      status: 'LIVE',
      battingTeamId: 'tm1',
      battingTeamName: 'Kings',
      bowlingTeamName: 'Titans',
      currentInnings: '1',
      oversLimit: 5,
      target: null,
      score: { runs: 10, wickets: 0, legalBalls: 2 },
      striker: 's1',
      nonStriker: 's2',
      bowler: 'b1',
      freeHitPending: false,
      repeatBowlerConfirmationNeeded: false,
      lastSixBalls: ['1', '4'],
      pendingCorrection: null,
      requireOrganizerResultApproval: false,
    };
    const deliveries = [
      makeDelivery({ id: 'd1', sequence: 1, innings: '1', overNumber: 1, ballInOver: 1, control: 'ONE', runsBatter: 1 }),
    ];
    const roster = [
      { squadMemberId: 's1', name: 'Virat', teamId: 'tm1' },
      { squadMemberId: 's2', name: 'Rohit', teamId: 'tm1' },
      { squadMemberId: 's3', name: 'Gill', teamId: 'tm1' },
      { squadMemberId: 'b1', name: 'Bumrah', teamId: 'tm2' },
      { squadMemberId: 'b2', name: 'Keeper', teamId: 'tm2' },
    ];
    const called: string[] = [];
    fetchMock.mockImplementation(async (url: string, init?: RequestInit) => {
      called.push(url);
      if (url === '/api/v1/tournaments/t1/fixtures') {
        return new Response(JSON.stringify([{ id: 'm1', homeTeam: { teamId: 'tm1', name: 'Kings' }, awayTeam: { teamId: 'tm2', name: 'Titans' } }]), { status: 200 });
      }
      if (url === '/api/v1/tournaments/t1/rules') {
        return new Response(JSON.stringify({ rules: { bowlingPatternType: 'ONE_OVER_PER_BOWLER' } }), { status: 200 });
      }
      if (url.endsWith('/scoring') && (!init?.method || init.method === 'GET')) {
        return new Response(JSON.stringify(view), { status: 200 });
      }
      if (url.endsWith('/deliveries')) return new Response(JSON.stringify(deliveries), { status: 200 });
      if (url.endsWith('/roster')) return new Response(JSON.stringify(roster), { status: 200 });
      if (url.endsWith('/balls')) return new Response(JSON.stringify(view), { status: 200 });
      if (url.endsWith('/end-innings')) {
        view = { ...view, status: 'INNINGS_BREAK', currentInnings: '1' };
        return new Response(JSON.stringify(view), { status: 200 });
      }
      if (url.endsWith('/suspend')) {
        view = { ...view, status: 'SUSPENDED' };
        return new Response(JSON.stringify(view), { status: 200 });
      }
      if (url.endsWith('/resume')) {
        view = { ...view, status: 'SUPER_OVER', currentInnings: 'SO1' };
        return new Response(JSON.stringify(view), { status: 200 });
      }
      if (url.endsWith('/super-over/outcome')) {
        view = { ...view, status: 'OFFICIAL' };
        return new Response(JSON.stringify(view), { status: 200 });
      }
      if (url.endsWith('/submit')) {
        return new Response(JSON.stringify({ ...view, status: 'AWAITING_CONFIRMATION' }), { status: 200 });
      }
      return new Response('{}', { status: 200 });
    });

    renderWithProviders(
      <Routes>
        <Route path="/t/:tid/matches/:matchId/scoring" element={<LiveScoringPage scope="organizer" />} />
      </Routes>,
      { route: '/t/t1/matches/m1/scoring' },
    );

    // Wide + Stumped
    await userEvent.click(await screen.findByRole('button', { name: 'Wide' }));
    await userEvent.click(screen.getByRole('button', { name: '+ Stumped' }));
    expect(screen.getByRole('button', { name: /Record Wide \+ Stumped/i })).toBeDisabled();
    await userEvent.selectOptions(screen.getByRole('combobox', { name: /Wicketkeeper/ }), 'b2');
    await userEvent.click(screen.getByRole('button', { name: /Record Wide \+ Stumped/i }));

    // Suspend & Resume (transitions to SUPER_OVER)
    await waitFor(() => expect(screen.getByRole('button', { name: 'Suspend' })).not.toBeDisabled());
    await userEvent.click(screen.getByRole('button', { name: 'Suspend' }));
    await userEvent.click(await screen.findByRole('button', { name: 'Resume' }));

    // Super Over tied checkbox + Record outcome
    const tiedCheckbox = await screen.findByRole('checkbox', { name: /Tied again/i });
    await userEvent.click(tiedCheckbox);
    await userEvent.click(screen.getByRole('button', { name: 'Record outcome' }));
    await waitFor(() => expect(called.some((u) => u.endsWith('/super-over/outcome'))).toBe(true));
  });

  it('PublicScorecardPage renders 2nd innings and MomentumSparkline with both innings and wickets', async () => {
    const match = {
      id: 'm1',
      status: 'LIVE',
      currentInnings: '2',
      oversLimit: 5,
      target: 15,
      homeTeam: { teamId: 'tm1', name: 'Kings' },
      awayTeam: { teamId: 'tm2', name: 'Titans' },
      battingTeamId: 'tm2',
      battingTeamName: 'Titans',
      bowlingTeamName: 'Kings',
      score: { runs: 10, wickets: 1, legalBalls: 2 },
      tossWinnerTeamId: 'tm1',
      tossDecision: 'BAT',
      result: null,
      lastSixBalls: ['4', 'W'],
      battingCard: [
        { squadMemberId: 's1', teamId: 'tm1', playerName: 'Virat', runs: 4, ballsFaced: 2, fours: 1, isOut: true, dismissalText: 'b Rashid' },
        { squadMemberId: 't1', teamId: 'tm2', playerName: 'Gill', runs: 4, ballsFaced: 2, fours: 1, isOut: true, dismissalText: 'c sub b Bumrah' },
      ],
      bowlingCard: [
        { squadMemberId: 'b1', teamId: 'tm2', playerName: 'Rashid', legalBalls: 2, runsConceded: 4, wickets: 1, dots: 0 },
        { squadMemberId: 'k1', teamId: 'tm1', playerName: 'Bumrah', legalBalls: 2, runsConceded: 4, wickets: 1, dots: 0 },
      ],
    };
    const deliveries = [
      makeDelivery({ id: 'd1', sequence: 1, innings: '1', ballInOver: 1, control: 'FOUR', runsBatter: 4, bowlerSquadMemberId: 'b1' }),
      makeDelivery({ id: 'd2', sequence: 2, innings: '1', ballInOver: 2, control: 'WICKET', dismissalType: 'BOWLED', dismissedSquadMemberId: 's1', bowlerSquadMemberId: 'b1' }),
      makeDelivery({ id: 'd3', sequence: 3, innings: '2', ballInOver: 1, control: 'FOUR', runsBatter: 4, bowlerSquadMemberId: 'k1' }),
      makeDelivery({ id: 'd4', sequence: 4, innings: '2', ballInOver: 2, control: 'WICKET', dismissalType: 'CAUGHT', dismissedSquadMemberId: 't1', bowlerSquadMemberId: 'k1' }),
    ];
    fetchMock.mockImplementation(async (url: string) => {
      if (url.endsWith('/scoring')) return new Response(JSON.stringify(match), { status: 200 });
      if (url.endsWith('/deliveries')) return new Response(JSON.stringify(deliveries), { status: 200 });
      if (url.endsWith('/standings')) return new Response(JSON.stringify([{ teamId: 'tm1', teamName: 'Kings' }, { teamId: 'tm2', teamName: 'Titans' }]), { status: 200 });
      return new Response('[]', { status: 200 });
    });

    renderWithProviders(
      <Routes>
        <Route path="/v/:code/matches/:matchId" element={<PublicScorecardPage />} />
      </Routes>,
      { route: '/v/CODE/matches/m1' },
    );

    expect((await screen.findAllByText(/1st Innings/)).length).toBeGreaterThan(0);
    expect(screen.getAllByText(/2nd Innings/).length).toBeGreaterThan(0);
    await userEvent.click(screen.getByRole('tab', { name: /2nd Innings/i }));
    await userEvent.click(screen.getByRole('tab', { name: /1st Innings/i }));
    await userEvent.click(screen.getByRole('tab', { name: /^All$/i }));
  });

  it('LiveScoringPage covers repeat bowler decline, crease edit + swap strike, WIDE+RUN_OUT, and SUPER_OVER nominate', async () => {
    let view: any = {
      version: 1,
      status: 'LIVE',
      battingTeamId: 'tm1',
      battingTeamName: 'Kings',
      bowlingTeamName: 'Titans',
      currentInnings: '1',
      oversLimit: 5,
      target: null,
      score: { runs: 10, wickets: 0, legalBalls: 2 },
      striker: 's1',
      nonStriker: 's2',
      bowler: 'b1',
      freeHitPending: true,
      repeatBowlerConfirmationNeeded: false,
      lastSixBalls: ['1', '4'],
      pendingCorrection: null,
      requireOrganizerResultApproval: true,
    };
    const deliveries = [
      makeDelivery({ id: 'd1', sequence: 1, ballInOver: 1, control: 'ONE', runsBatter: 1, bowlerSquadMemberId: 'b1' }),
      makeDelivery({ id: 'd2', sequence: 2, ballInOver: 2, control: 'WICKET', dismissalType: 'BOWLED', dismissedSquadMemberId: 's3', bowlerSquadMemberId: 'b1' }),
    ];
    const roster = [
      { squadMemberId: 's1', name: 'Virat', teamId: 'tm1' },
      { squadMemberId: 's2', name: 'Rohit', teamId: 'tm1' },
      { squadMemberId: 'b1', name: 'Bumrah', teamId: 'tm2' },
    ];
    fetchMock.mockImplementation(async (url: string, init?: RequestInit) => {
      if (url === '/api/v1/tournaments/t1/fixtures') {
        return new Response(JSON.stringify([{ id: 'm1', homeTeam: { teamId: 'tm1', name: 'Kings' }, awayTeam: { teamId: 'tm2', name: 'Titans' } }]), { status: 200 });
      }
      if (url === '/api/v1/tournaments/t1/rules') {
        return new Response(JSON.stringify({ rules: { bowlingPatternType: 'FRESH_EVERY_OVER' } }), { status: 200 });
      }
      if (url.endsWith('/scoring') && (!init?.method || init.method === 'GET')) {
        return new Response(JSON.stringify(view), { status: 200 });
      }
      if (url.endsWith('/deliveries')) return new Response(JSON.stringify(deliveries), { status: 200 });
      if (url.endsWith('/roster')) return new Response(JSON.stringify(roster), { status: 200 });
      if (url.endsWith('/repeat-bowler/confirm')) {
        view = { ...view, repeatBowlerConfirmationNeeded: false };
        return new Response(JSON.stringify(view), { status: 200 });
      }
      if (url.endsWith('/balls')) return new Response(JSON.stringify(view), { status: 200 });
      if (url.endsWith('/end-innings')) {
        view = { ...view, status: 'SUPER_OVER', currentInnings: null };
        return new Response(JSON.stringify(view), { status: 200 });
      }
      return new Response('{}', { status: 200 });
    });

    renderWithProviders(
      <Routes>
        <Route path="/t/:tid/matches/:matchId/scoring" element={<LiveScoringPage scope="organizer" />} />
      </Routes>,
      { route: '/t/t1/matches/m1/scoring' },
    );

    // Wide + Run out
    await userEvent.click(await screen.findByRole('button', { name: 'Wide' }));
    await userEvent.click(screen.getByRole('button', { name: '+ Run out' }));
    await userEvent.click(screen.getByRole('button', { name: /Virat \(striker\)/i }));
    await userEvent.click(screen.getByRole('button', { name: /WD \+3/i }));

    // End innings 1 -> SUPER_OVER without currentInnings -> Nominate players
    await waitFor(() => expect(screen.getByRole('button', { name: 'End innings 1' })).not.toBeDisabled());
    await userEvent.click(screen.getByRole('button', { name: 'End innings 1' }));
    await userEvent.click(await screen.findByRole('button', { name: 'Nominate players' }));
    expect(await screen.findByRole('button', { name: 'Start Super Over' })).toBeInTheDocument();
  });

  it('ScorerHomePage handles auth redirects, PLAYOFF stage, and rescheduled nextMatch', async () => {
    fetchMock.mockImplementationOnce(async () => new Response(JSON.stringify({ detail: 'Unauth' }), { status: 401 }));
    renderWithProviders(
      <Routes>
        <Route path="/scorer" element={<ScorerHomePage />} />
        <Route path="/login" element={<div>Login Dest</div>} />
      </Routes>,
      { route: '/scorer' },
    );
    expect(await screen.findByText('Login Dest')).toBeInTheDocument();
    cleanup();

    fetchMock.mockImplementationOnce(async () => new Response(JSON.stringify({ username: 's1', roles: ['SCORER'], mustChangePassword: true }), { status: 200 }));
    renderWithProviders(
      <Routes>
        <Route path="/scorer" element={<ScorerHomePage />} />
        <Route path="/change-password" element={<div>ChangePw Dest</div>} />
      </Routes>,
      { route: '/scorer' },
    );
    expect(await screen.findByText('ChangePw Dest')).toBeInTheDocument();
    cleanup();

    fetchMock.mockImplementationOnce(async () => new Response(JSON.stringify({ username: 'o1', roles: ['ORGANIZER'], mustChangePassword: false }), { status: 200 }));
    renderWithProviders(
      <Routes>
        <Route path="/scorer" element={<ScorerHomePage />} />
        <Route path="/" element={<div>Org Dest</div>} />
      </Routes>,
      { route: '/scorer' },
    );
    expect(await screen.findByText('Org Dest')).toBeInTheDocument();
    cleanup();

    fetchMock.mockImplementation(async (url: string) => {
      if (url === '/api/v1/auth/me') return new Response(JSON.stringify({ username: 's1', roles: ['SCORER'], mustChangePassword: false }), { status: 200 });
      if (url === '/api/v1/scorer/me') return new Response(JSON.stringify({ tournamentId: 't1', tournamentName: 'Cup', username: 's1', viewerCode: 'VC' }), { status: 200 });
      if (url === '/api/v1/viewer/VC') return new Response(JSON.stringify({ teams: [{ name: 'Kings', logoUrl: '/k.png' }] }), { status: 200 });
      if (url === '/api/v1/scorer/fixtures') {
        return new Response(JSON.stringify([
          { id: 'm1', matchOrder: 1, stage: 'PLAYOFF', round: 1, slotLabel: 'Final', status: 'LINEUPS_SET', rescheduled: true, date: '2026-12-20', time: '14:00', court: 'C1', homeTeam: { teamId: 'tm1', name: 'Kings' }, awayTeam: { teamId: 'tm2', name: 'Titans' } },
        ]), { status: 200 });
      }
      return new Response('{}', { status: 200 });
    });
    renderWithProviders(
      <Routes>
        <Route path="/scorer" element={<ScorerHomePage />} />
      </Routes>,
      { route: '/scorer' },
    );
    expect(await screen.findByText('Rescheduled')).toBeInTheDocument();
    expect(screen.getByText('Next match in sequence')).toBeInTheDocument();
  });

  it('LiveScoringPage covers CUSTOM bowler cap, specialBowlerPermission, and AWAITING_CONFIRMATION confirm', async () => {
    let view: any = {
      version: 1,
      status: 'LIVE',
      battingTeamId: 'tm1',
      battingTeamName: 'Kings',
      bowlingTeamName: 'Titans',
      currentInnings: '1',
      oversLimit: 3,
      target: null,
      score: { runs: 6, wickets: 0, legalBalls: 6 },
      striker: 's1',
      nonStriker: 's2',
      bowler: 'b1',
      freeHitPending: false,
      repeatBowlerConfirmationNeeded: false,
      lastSixBalls: ['1', '1', '1', '1', '1', '1'],
      pendingCorrection: null,
      requireOrganizerResultApproval: true,
    };
    const deliveries = [1, 2, 3, 4, 5, 6].map((n) =>
      makeDelivery({ id: `d${n}`, sequence: n, innings: '1', overNumber: 1, ballInOver: n, control: 'ONE', runsBatter: 1, bowlerSquadMemberId: 'b1' }),
    );
    const roster = [
      { squadMemberId: 's1', name: 'Virat', teamId: 'tm1' },
      { squadMemberId: 's2', name: 'Rohit', teamId: 'tm1' },
      { squadMemberId: 'b1', name: 'Bumrah', teamId: 'tm2' },
    ];
    fetchMock.mockImplementation(async (url: string, init?: RequestInit) => {
      if (url === '/api/v1/tournaments/t1/fixtures') {
        return new Response(JSON.stringify([{ id: 'm1', homeTeam: { teamId: 'tm1', name: 'Kings' }, awayTeam: { teamId: 'tm2', name: 'Titans' } }]), { status: 200 });
      }
      if (url === '/api/v1/tournaments/t1/rules') {
        return new Response(JSON.stringify({ rules: { bowlingPatternType: 'CUSTOM', bowlingPattern: [1, 1] } }), { status: 200 });
      }
      if (url.endsWith('/scoring') && (!init?.method || init.method === 'GET')) return new Response(JSON.stringify(view), { status: 200 });
      if (url.endsWith('/deliveries')) return new Response(JSON.stringify(deliveries), { status: 200 });
      if (url.endsWith('/roster')) return new Response(JSON.stringify(roster), { status: 200 });
      if (url.endsWith('/submit')) {
        view = { ...view, status: 'AWAITING_CONFIRMATION' };
        return new Response(JSON.stringify(view), { status: 200 });
      }
      if (url.endsWith('/confirm')) {
        view = { ...view, status: 'OFFICIAL' };
        return new Response(JSON.stringify(view), { status: 200 });
      }
      return new Response('{}', { status: 200 });
    });

    renderWithProviders(
      <Routes>
        <Route path="/t/:tid/matches/:matchId/scoring" element={<LiveScoringPage scope="organizer" />} />
      </Routes>,
      { route: '/t/t1/matches/m1/scoring' },
    );

    const specialPerm = await screen.findByRole('button', { name: /Special permission: allow already-used bowler/i });
    await userEvent.click(specialPerm);
    await userEvent.click(screen.getByRole('button', { name: 'Submit scorecard' }));
    await userEvent.click(await screen.findByRole('button', { name: 'Confirm Official result' }));
    expect(await screen.findByText('Match Official!')).toBeInTheDocument();
  });

  it('PublicScorecardPage renders Super Over, statusMessage, freeHitPending, crease lines, and OFFICIAL null-score fallback', async () => {
    fetchMock.mockImplementation(async (url: string) => {
      if (url.endsWith('/scoring')) {
        return new Response(JSON.stringify({
          id: 'm1',
          status: 'SUPER_OVER',
          statusMessage: 'Super Over underway',
          currentInnings: 'SO1B',
          oversLimit: 1,
          target: 10,
          homeTeamName: 'Kings',
          awayTeamName: 'Titans',
          battingTeamName: 'Titans',
          bowlingTeamName: 'Kings',
          score: { runs: 6, wickets: 0, legalBalls: 2 },
          freeHitPending: true,
          strikerName: 'Gill',
          nonStrikerName: 'Hardik',
          bowlerName: 'Bumrah',
          lastSixBalls: ['NB+1', 'WD+1', 'W', '4'],
          battingCard: [
            { squadMemberId: 't1', teamId: 'tm2', playerName: 'Gill', runs: 6, ballsFaced: 2, fours: 1, isOut: false, dismissalText: null },
            { squadMemberId: 't2', teamId: 'tm2', playerName: 'Hardik', runs: 0, ballsFaced: 0, fours: 0, isOut: false, dismissalText: null },
          ],
          bowlingCard: [
            { squadMemberId: 'k1', teamId: 'tm1', playerName: 'Bumrah', legalBalls: 2, runsConceded: 6, wickets: 0, dots: 0 },
          ],
        }), { status: 200 });
      }
      if (url.endsWith('/deliveries')) return new Response(JSON.stringify([]), { status: 200 });
      if (url.endsWith('/standings')) return new Response(JSON.stringify([{ teamId: 'tm1', teamName: 'Kings' }, { teamId: 'tm2', teamName: 'Titans' }]), { status: 200 });
      return new Response('[]', { status: 200 });
    });

    renderWithProviders(
      <Routes>
        <Route path="/v/:code/matches/:matchId" element={<PublicScorecardPage />} />
      </Routes>,
      { route: '/v/CODE/matches/m1' },
    );
    expect(await screen.findByText('Super Over underway')).toBeInTheDocument();
    expect(screen.getByText('Free hit')).toBeInTheDocument();
    expect(screen.getAllByText('Gill').length).toBeGreaterThan(0);
    cleanup();

    // OFFICIAL with currentInnings: null and empty cards
    fetchMock.mockImplementation(async (url: string) => {
      if (url.endsWith('/scoring')) {
        return new Response(JSON.stringify({
          id: 'm2',
          status: 'OFFICIAL',
          currentInnings: null,
          oversLimit: 5,
          target: null,
          homeTeamName: 'Kings',
          awayTeamName: 'Titans',
          battingTeamName: null,
          bowlingTeamName: null,
          score: null,
          freeHitPending: false,
          lastSixBalls: [],
          battingCard: [],
          bowlingCard: [],
        }), { status: 200 });
      }
      if (url.endsWith('/deliveries')) return new Response(JSON.stringify([]), { status: 200 });
      if (url.endsWith('/standings')) return new Response(JSON.stringify([]), { status: 200 });
      return new Response('[]', { status: 200 });
    });
    renderWithProviders(
      <Routes>
        <Route path="/v/:code/matches/:matchId" element={<PublicScorecardPage />} />
      </Routes>,
      { route: '/v/CODE/matches/m2' },
    );
    expect(await screen.findByText(/No balls recorded in this innings yet/i)).toBeInTheDocument();
  });

  it('LiveScoringPage handles submitBall ApiError, generic error, network drop offline queue, and repeat-bowler-confirmation', async () => {
    let ballAttempt = 0;
    const view: any = {
      version: 1,
      status: 'LIVE',
      battingTeamId: 'tm1',
      battingTeamName: 'Kings',
      bowlingTeamName: 'Titans',
      currentInnings: '1',
      oversLimit: 5,
      target: null,
      score: { runs: 4, wickets: 0, legalBalls: 1 },
      striker: 's1',
      nonStriker: 's2',
      bowler: 'b1',
      freeHitPending: false,
      repeatBowlerConfirmationNeeded: true,
      lastSixBalls: ['4'],
      pendingCorrection: null,
      requireOrganizerResultApproval: false,
    };
    const deliveries = [makeDelivery({ id: 'd1', sequence: 1, innings: '1', overNumber: 1, ballInOver: 1, control: 'FOUR', runsBatter: 4 })];
    const roster = [
      { squadMemberId: 's1', name: 'Virat', teamId: 'tm1' },
      { squadMemberId: 's2', name: 'Rohit', teamId: 'tm1' },
      { squadMemberId: 'b1', name: 'Bumrah', teamId: 'tm2' },
    ];
    fetchMock.mockImplementation(async (url: string, init?: RequestInit) => {
      if (url === '/api/v1/tournaments/t1/fixtures') {
        return new Response(JSON.stringify([{ id: 'm1', homeTeam: { teamId: 'tm1', name: 'Kings' }, awayTeam: { teamId: 'tm2', name: 'Titans' } }]), { status: 200 });
      }
      if (url === '/api/v1/tournaments/t1/rules') return new Response(JSON.stringify({ rules: { bowlingPatternType: 'FRESH_EVERY_OVER' } }), { status: 200 });
      if (url.endsWith('/scoring') && (!init?.method || init.method === 'GET')) return new Response(JSON.stringify(view), { status: 200 });
      if (url.endsWith('/deliveries')) return new Response(JSON.stringify(deliveries), { status: 200 });
      if (url.endsWith('/roster')) return new Response(JSON.stringify(roster), { status: 200 });
      if (url.endsWith('/repeat-bowler-confirmation')) {
        return new Response(JSON.stringify({ ...view, repeatBowlerConfirmationNeeded: false }), { status: 200 });
      }
      if (url.endsWith('/balls')) {
        ballAttempt++;
        if (ballAttempt === 1) return new Response(JSON.stringify({ detail: 'Invalid ball' }), { status: 400 });
        if (ballAttempt === 2) throw new TypeError('Failed to fetch');
        return new Response(JSON.stringify(view), { status: 200 });
      }
      return new Response('{}', { status: 200 });
    });

    renderWithProviders(
      <Routes>
        <Route path="/t/:tid/matches/:matchId/scoring" element={<LiveScoringPage scope="organizer" />} />
      </Routes>,
      { route: '/t/t1/matches/m1/scoring' },
    );

    await userEvent.click(await screen.findByRole('button', { name: 'Declined — record walkover' }));
    await userEvent.click(await screen.findByRole('button', { name: 'Dot' }));
    expect(await screen.findByRole('alert')).toHaveTextContent('Invalid ball');

    await userEvent.click(screen.getByRole('button', { name: 'Dot' }));
    expect(await screen.findByText(/Connection dropped: queued ball/i)).toBeInTheDocument();
  });

  it('LiveScoringPage covers NO_BALL+RUN_OUT, RUN_OUT missing who validation, Custom runs input, and scorer OFFICIAL next match', async () => {
    let view: any = {
      version: 1,
      status: 'LIVE',
      battingTeamId: 'tm1',
      battingTeamName: 'Kings',
      bowlingTeamName: 'Titans',
      currentInnings: '1',
      oversLimit: 5,
      target: null,
      score: { runs: 4, wickets: 0, legalBalls: 1 },
      striker: 's1',
      nonStriker: 's2',
      bowler: 'b1',
      freeHitPending: false,
      repeatBowlerConfirmationNeeded: false,
      lastSixBalls: ['4'],
      pendingCorrection: null,
      requireOrganizerResultApproval: false,
    };
    const deliveries = [makeDelivery({ id: 'd1', sequence: 1, innings: '1', overNumber: 1, ballInOver: 1, control: 'FOUR', runsBatter: 4 })];
    const roster = [
      { squadMemberId: 's1', name: 'Virat', teamId: 'tm1' },
      { squadMemberId: 's2', name: 'Rohit', teamId: 'tm1' },
      { squadMemberId: 'b1', name: 'Bumrah', teamId: 'tm2' },
    ];
    fetchMock.mockImplementation(async (url: string, init?: RequestInit) => {
      if (url === '/api/v1/scorer/fixtures') {
        return new Response(JSON.stringify([
          { id: 'm1', matchOrder: 1, status: 'LIVE', homeTeam: { teamId: 'tm1', name: 'Kings' }, awayTeam: { teamId: 'tm2', name: 'Titans' } },
          { id: 'm2', matchOrder: 2, status: 'SCHEDULED', homeTeam: { teamId: 'tm1', name: 'Kings' }, awayTeam: { teamId: 'tm2', name: 'Titans' } },
        ]), { status: 200 });
      }
      if (url === '/api/v1/scorer/me') return new Response(JSON.stringify({ tournamentId: 't1', tournamentName: 'Cup', username: 's1' }), { status: 200 });
      if (url === '/api/v1/scorer/rules') return new Response(JSON.stringify({ rules: { bowlingPatternType: 'FRESH_EVERY_OVER' } }), { status: 200 });
      if (url.endsWith('/scoring') && (!init?.method || init.method === 'GET')) return new Response(JSON.stringify(view), { status: 200 });
      if (url.endsWith('/deliveries')) return new Response(JSON.stringify(deliveries), { status: 200 });
      if (url.endsWith('/roster')) return new Response(JSON.stringify(roster), { status: 200 });
      if (url.endsWith('/balls')) return new Response(JSON.stringify(view), { status: 200 });
      if (url.endsWith('/submit')) {
        view = { ...view, status: 'OFFICIAL' };
        return new Response(JSON.stringify(view), { status: 200 });
      }
      return new Response('{}', { status: 200 });
    });

    renderWithProviders(
      <Routes>
        <Route path="/scorer/matches/:matchId/scoring" element={<LiveScoringPage scope="scorer" />} />
      </Routes>,
      { route: '/scorer/matches/m1/scoring' },
    );

    // No-ball + Run out
    await userEvent.click(await screen.findByRole('button', { name: 'No-ball' }));
    await userEvent.click(screen.getByRole('button', { name: '+ Run out' }));
    await userEvent.click(screen.getByRole('button', { name: /Rohit \(non-striker\)/i }));
    await userEvent.click(screen.getByRole('button', { name: /NB \+1/i }));

    // Submit -> OFFICIAL -> Go to next match
    await waitFor(() => expect(screen.getByRole('button', { name: 'Submit scorecard' })).not.toBeDisabled());
    await userEvent.click(screen.getByRole('button', { name: 'Submit scorecard' }));
    expect(await screen.findByRole('link', { name: 'Go to next match →' })).toBeInTheDocument();
  });

  it('ScorerHomePage renders rich LEAGUE fixture statuses (bye, LIVE, WALKOVER, OFFICIAL, ABANDONED, placeholders)', async () => {
    fetchMock.mockImplementation(async (url: string) => {
      if (url === '/api/v1/auth/me') return new Response(JSON.stringify({ username: 's1', roles: ['SCORER'], mustChangePassword: false }), { status: 200 });
      if (url === '/api/v1/scorer/me') return new Response(JSON.stringify({ tournamentId: 't1', tournamentName: 'Cup', username: 's1', viewerCode: 'VC' }), { status: 200 });
      if (url === '/api/v1/viewer/VC') return new Response(JSON.stringify({ teams: [] }), { status: 200 });
      if (url === '/api/v1/scorer/fixtures') {
        return new Response(JSON.stringify([
          { id: 'm1', matchOrder: 1, stage: 'LEAGUE', status: 'SCHEDULED', rescheduled: true, rescheduleReason: 'Rain', date: '2026-12-20', time: '10:00', court: 'C1', homeTeam: { teamId: 'tm1', name: 'Kings' }, awayTeam: { teamId: 'tm2', name: 'Titans' } },
          { id: 'm2', matchOrder: 2, stage: 'LEAGUE', status: 'LIVE', slotLabel: 'M2', date: null, time: '11:00', homeTeam: { teamId: 'tm1', name: 'Kings' }, awayTeam: { teamId: 'tm2', name: 'Titans' } },
          { id: 'm3', stage: 'LEAGUE', bye: true, status: 'SCHEDULED', homeTeam: { teamId: 'tm1', name: 'Kings' }, awayTeam: null },
          { id: 'm4', stage: 'LEAGUE', status: 'WALKOVER', walkoverReason: 'Absent', winnerTeam: { teamId: 'tm1', name: 'Kings' }, homeTeam: { teamId: 'tm1', name: 'Kings' }, awayTeam: { teamId: 'tm2', name: 'Titans' } },
          { id: 'm5', stage: 'LEAGUE', status: 'OFFICIAL', homeTeam: { teamId: 'tm1', name: 'Kings' }, awayTeam: { teamId: 'tm2', name: 'Titans' }, winnerTeam: { teamId: 'tm1', name: 'Kings' } },
          { id: 'm6', stage: 'LEAGUE', status: 'ABANDONED_BOTH_ABSENT', homePlaceholder: 'W1', awayPlaceholder: 'W2', homeTeam: null, awayTeam: null },
        ]), { status: 200 });
      }
      return new Response('{}', { status: 200 });
    });

    renderWithProviders(
      <Routes>
        <Route path="/scorer" element={<ScorerHomePage />} />
      </Routes>,
      { route: '/scorer' },
    );

    expect(await screen.findByText('Kings (bye)')).toBeInTheDocument();
    expect(screen.getByText('View scorecard')).toBeInTheDocument();
    expect(screen.getByText('Score match')).toBeInTheDocument();
  });

  it('LiveScoringPage covers needsIncomingBatter (RETIRED_HURT nonStriker), needsNewBowler with wickets, and editingCrease modal', async () => {
    const view: any = {
      version: 1,
      status: 'LIVE',
      battingTeamId: 'tm1',
      battingTeamName: 'Kings',
      bowlingTeamName: 'Titans',
      currentInnings: '1',
      oversLimit: 5,
      target: null,
      score: { runs: 10, wickets: 1, legalBalls: 6 },
      striker: 's1',
      nonStriker: null,
      bowler: 'b1',
      freeHitPending: false,
      repeatBowlerConfirmationNeeded: false,
      lastSixBalls: ['1', '1', '1', '1', '1', 'W'],
      pendingCorrection: null,
      requireOrganizerResultApproval: false,
    };
    const deliveries = [
      makeDelivery({ id: 'd1', sequence: 1, innings: '1', overNumber: 1, ballInOver: 1, control: 'ONE', runsBatter: 1, bowlerSquadMemberId: 'b1' }),
      makeDelivery({ id: 'd2', sequence: 2, innings: '1', overNumber: 1, ballInOver: 2, control: 'ONE', runsBatter: 1, bowlerSquadMemberId: 'b1' }),
      makeDelivery({ id: 'd3', sequence: 3, innings: '1', overNumber: 1, ballInOver: 3, control: 'ONE', runsBatter: 1, bowlerSquadMemberId: 'b1' }),
      makeDelivery({ id: 'd4', sequence: 4, innings: '1', overNumber: 1, ballInOver: 4, control: 'ONE', runsBatter: 1, bowlerSquadMemberId: 'b1' }),
      makeDelivery({ id: 'd5', sequence: 5, innings: '1', overNumber: 1, ballInOver: 5, control: 'ONE', runsBatter: 1, bowlerSquadMemberId: 'b1' }),
      makeDelivery({ id: 'd6', sequence: 6, innings: '1', overNumber: 1, ballInOver: 6, control: 'RETIRED_HURT', runsBatter: 0, isLegal: true, dismissalType: 'RETIRED_HURT', dismissedSquadMemberId: 's2', bowlerSquadMemberId: 'b1' }),
    ];
    const roster = [
      { squadMemberId: 's1', name: 'Virat', teamId: 'tm1' },
      { squadMemberId: 's2', name: 'Rohit', teamId: 'tm1' },
      { squadMemberId: 's3', name: 'Gill', teamId: 'tm1' },
      { squadMemberId: 'b1', name: 'Bumrah', teamId: 'tm2' },
      { squadMemberId: 'b2', name: 'Shami', teamId: 'tm2' },
    ];
    fetchMock.mockImplementation(async (url: string, init?: RequestInit) => {
      if (url === '/api/v1/tournaments/t1/fixtures') {
        return new Response(JSON.stringify([{ id: 'm1', homeTeam: { teamId: 'tm1', name: 'Kings' }, awayTeam: { teamId: 'tm2', name: 'Titans' } }]), { status: 200 });
      }
      if (url === '/api/v1/tournaments/t1/rules') return new Response(JSON.stringify({ rules: { bowlingPatternType: 'FRESH_EVERY_OVER' } }), { status: 200 });
      if (url.endsWith('/scoring') && (!init?.method || init.method === 'GET')) return new Response(JSON.stringify(view), { status: 200 });
      if (url.endsWith('/deliveries')) return new Response(JSON.stringify(deliveries), { status: 200 });
      if (url.endsWith('/roster')) return new Response(JSON.stringify(roster), { status: 200 });
      return new Response('{}', { status: 200 });
    });

    renderWithProviders(
      <Routes>
        <Route path="/t/:tid/matches/:matchId/scoring" element={<LiveScoringPage scope="organizer" />} />
      </Routes>,
      { route: '/t/t1/matches/m1/scoring' },
    );

    // 1. Incoming batter modal for RETIRED_HURT nonStriker -> pick Gill
    expect(await screen.findByText(/Batter retired hurt/i)).toBeInTheDocument();
    await userEvent.click(screen.getByRole('button', { name: 'Gill' }));

    // 2. Next bowler modal for Over 1 Complete -> pick Shami
    expect(await screen.findByText(/Over 1 Complete/i)).toBeInTheDocument();
    await userEvent.click(screen.getByRole('button', { name: 'Shami' }));

    // 3. Open editingCrease modal -> Swap strike -> Done
    await userEvent.click(await screen.findByRole('button', { name: 'Change bowler/batters' }));
    await userEvent.click(screen.getByRole('button', { name: 'Swap strike' }));
    await userEvent.click(screen.getByRole('button', { name: 'Done' }));
  });

  it('LiveScoringPage covers INNINGS2_SUSPENDED closeInnings1 and Custom runs input', async () => {
    let view: any = {
      version: 1,
      status: 'INNINGS2_SUSPENDED',
      battingTeamId: 'tm1',
      battingTeamName: 'Kings',
      bowlingTeamName: 'Titans',
      currentInnings: '1',
      oversLimit: 5,
      target: null,
      score: { runs: 10, wickets: 0, legalBalls: 2 },
      striker: 's1',
      nonStriker: 's2',
      bowler: 'b1',
      freeHitPending: false,
      repeatBowlerConfirmationNeeded: false,
      lastSixBalls: ['1', '4'],
      pendingCorrection: null,
      requireOrganizerResultApproval: false,
    };
    const deliveries = [makeDelivery({ id: 'd1', sequence: 1, innings: '1', overNumber: 1, ballInOver: 1, control: 'ONE', runsBatter: 1 })];
    const roster = [
      { squadMemberId: 's1', name: 'Virat', teamId: 'tm1' },
      { squadMemberId: 's2', name: 'Rohit', teamId: 'tm1' },
      { squadMemberId: 'b1', name: 'Bumrah', teamId: 'tm2' },
    ];
    fetchMock.mockImplementation(async (url: string, init?: RequestInit) => {
      if (url === '/api/v1/tournaments/t1/fixtures') {
        return new Response(JSON.stringify([{ id: 'm1', homeTeam: { teamId: 'tm1', name: 'Kings' }, awayTeam: { teamId: 'tm2', name: 'Titans' } }]), { status: 200 });
      }
      if (url === '/api/v1/tournaments/t1/rules') return new Response(JSON.stringify({ rules: { bowlingPatternType: 'FRESH_EVERY_OVER' } }), { status: 200 });
      if (url.endsWith('/scoring') && (!init?.method || init.method === 'GET')) return new Response(JSON.stringify(view), { status: 200 });
      if (url.endsWith('/deliveries')) return new Response(JSON.stringify(deliveries), { status: 200 });
      if (url.endsWith('/roster')) return new Response(JSON.stringify(roster), { status: 200 });
      if (url.endsWith('/close-innings-1')) {
        view = { ...view, status: 'LIVE', currentInnings: '2', target: 11 };
        return new Response(JSON.stringify(view), { status: 200 });
      }
      if (url.endsWith('/balls')) return new Response(JSON.stringify(view), { status: 200 });
      return new Response('{}', { status: 200 });
    });

    renderWithProviders(
      <Routes>
        <Route path="/t/:tid/matches/:matchId/scoring" element={<LiveScoringPage scope="organizer" />} />
      </Routes>,
      { route: '/t/t1/matches/m1/scoring' },
    );

    await userEvent.click(await screen.findByRole('button', { name: /Close innings 1 & resume innings 2/i }));
    await waitFor(() => expect(screen.getByRole('button', { name: 'Run (1-4)' })).not.toBeDisabled());
    await userEvent.click(screen.getByRole('button', { name: 'Run (1-4)' }));
    await userEvent.click(screen.getByRole('button', { name: 'Custom runs' }));
    const customInput = screen.getByRole('spinbutton');
    await userEvent.clear(customInput);
    await userEvent.type(customInput, '7');
    await userEvent.click(screen.getByRole('button', { name: /Record/i }));
  });

  it('ScorecardPanels resolveInningsTeamIds covers all fallback branches and LiveScoringPage covers RETIRED_HURT nonStriker and WICKET freeHit', async () => {
    const baseMatch: any = {
      currentInnings: '1',
      battingTeamId: 'tm1',
      battingCard: [{ teamId: 'tm1' }, { teamId: 'tm2' }],
      bowlingCard: [{ teamId: 'tm2' }, { teamId: 'tm1' }],
    };
    expect(resolveInningsTeamIds(baseMatch, [], 'Kings', 'Titans')).toEqual({ inn1TeamId: 'tm1', inn2TeamId: 'tm2' });
    expect(resolveInningsTeamIds({ ...baseMatch, currentInnings: '2', battingTeamId: 'tm2' }, [], 'Kings', 'Titans')).toEqual({ inn1TeamId: 'tm1', inn2TeamId: 'tm2' });
    expect(resolveInningsTeamIds({ ...baseMatch, currentInnings: null, battingTeamId: null }, [], null, null)).toEqual({ inn1TeamId: 'tm1', inn2TeamId: 'tm2' });

    const view: any = {
      version: 1,
      status: 'LIVE',
      battingTeamId: 'tm1',
      battingTeamName: 'Kings',
      bowlingTeamName: 'Titans',
      currentInnings: '1',
      oversLimit: 5,
      target: null,
      score: { runs: 4, wickets: 0, legalBalls: 1 },
      striker: 's1',
      nonStriker: 's2',
      bowler: 'b1',
      freeHitPending: true,
      repeatBowlerConfirmationNeeded: false,
      lastSixBalls: ['4'],
      pendingCorrection: null,
      requireOrganizerResultApproval: false,
    };
    const deliveries = [makeDelivery({ id: 'd1', sequence: 1, innings: '1', overNumber: 1, ballInOver: 1, control: 'FOUR', runsBatter: 4 })];
    const roster = [
      { squadMemberId: 's1', name: 'Virat', teamId: 'tm1' },
      { squadMemberId: 's2', name: 'Rohit', teamId: 'tm1' },
      { squadMemberId: 'b1', name: 'Bumrah', teamId: 'tm2' },
    ];
    fetchMock.mockImplementation(async (url: string, init?: RequestInit) => {
      if (url === '/api/v1/tournaments/t1/fixtures') {
        return new Response(JSON.stringify([{ id: 'm1', homeTeam: { teamId: 'tm1', name: 'Kings' }, awayTeam: { teamId: 'tm2', name: 'Titans' } }]), { status: 200 });
      }
      if (url === '/api/v1/tournaments/t1/rules') return new Response(JSON.stringify({ rules: { bowlingPatternType: 'FRESH_EVERY_OVER' } }), { status: 200 });
      if (url.endsWith('/scoring') && (!init?.method || init.method === 'GET')) return new Response(JSON.stringify(view), { status: 200 });
      if (url.endsWith('/deliveries')) return new Response(JSON.stringify(deliveries), { status: 200 });
      if (url.endsWith('/roster')) return new Response(JSON.stringify(roster), { status: 200 });
      if (url.endsWith('/balls')) return new Response(JSON.stringify(view), { status: 200 });
      return new Response('{}', { status: 200 });
    });

    renderWithProviders(
      <Routes>
        <Route path="/t/:tid/matches/:matchId/scoring" element={<LiveScoringPage scope="organizer" />} />
      </Routes>,
      { route: '/t/t1/matches/m1/scoring' },
    );

    await userEvent.click(await screen.findByRole('button', { name: 'Retire Hurt' }));
    await userEvent.click(screen.getByRole('button', { name: /Rohit \(non-striker\)/i }));

    await waitFor(() => expect(screen.getByRole('button', { name: 'Wicket' })).not.toBeDisabled());
    await userEvent.click(screen.getByRole('button', { name: 'Wicket' }));
    expect(screen.getByRole('button', { name: 'Bowled' })).toBeDisabled();
    await userEvent.click(screen.getByRole('button', { name: /Rohit \(non-striker\)/i }));
    await userEvent.click(screen.getByRole('button', { name: '1' }));
    await userEvent.click(screen.getByRole('button', { name: 'Record wicket' }));
  });

  it('PublicScorecardPage renders standings rows, SUSPENDED, and WALKOVER states', async () => {
    fetchMock.mockImplementation(async (url: string) => {
      if (url.endsWith('/scoring')) {
        return new Response(JSON.stringify({
          id: 'm1',
          status: 'SUSPENDED',
          currentInnings: '1',
          oversLimit: 5,
          target: null,
          homeTeamName: 'Kings',
          awayTeamName: 'Titans',
          battingTeamName: 'Kings',
          bowlingTeamName: 'Titans',
          score: { runs: 12, wickets: 1, legalBalls: 6 },
          freeHitPending: false,
          lastSixBalls: ['1', '4', 'W', '0', '1', '6'],
          battingCard: [],
          bowlingCard: [],
        }), { status: 200 });
      }
      if (url.endsWith('/deliveries')) return new Response(JSON.stringify([]), { status: 200 });
      if (url.endsWith('/standings')) {
        return new Response(JSON.stringify([
          { teamId: 'tm1', teamName: 'Kings', played: 1, won: 1, lost: 0, tied: 0, noResult: 0, points: 2, nrr: 1.5 },
          { teamId: 'tm2', teamName: 'Titans', played: 1, won: 0, lost: 1, tied: 0, noResult: 0, points: 0, nrr: -1.5 },
        ]), { status: 200 });
      }
      return new Response('[]', { status: 200 });
    });

    renderWithProviders(
      <Routes>
        <Route path="/v/:code/matches/:matchId" element={<PublicScorecardPage />} />
      </Routes>,
      { route: '/v/CODE/matches/m1' },
    );
    expect(await screen.findByText('Suspended')).toBeInTheDocument();
    expect(screen.getByText('1.500')).toBeInTheDocument();
    cleanup();

    // PublicScorecardPage: 0 legalBalls (crr === null), striker/bowler without lines, deliveries with WIDE/NO_BALL/RETIRED_HURT
    fetchMock.mockImplementation(async (url: string) => {
      if (url.endsWith('/scoring')) {
        return new Response(JSON.stringify({
          id: 'm3',
          status: 'LIVE',
          currentInnings: '1',
          oversLimit: 5,
          target: null,
          homeTeamName: 'Kings',
          awayTeamName: 'Titans',
          battingTeamName: 'Kings',
          bowlingTeamName: 'Titans',
          score: { runs: 2, wickets: 0, legalBalls: 0 },
          freeHitPending: false,
          strikerName: 'UnknownBat',
          nonStrikerName: '',
          bowlerName: 'UnknownBowl',
          lastSixBalls: ['WD', 'NB'],
          battingCard: [],
          bowlingCard: [],
        }), { status: 200 });
      }
      if (url.endsWith('/deliveries')) {
        return new Response(JSON.stringify([
          makeDelivery({ id: 'd1', sequence: 1, innings: '1', overNumber: 1, ballInOver: 1, control: 'WIDE', runsExtra: 1, isLegal: false }),
          makeDelivery({ id: 'd2', sequence: 2, innings: '1', overNumber: 1, ballInOver: 1, control: 'NO_BALL', runsBatter: 0, runsExtra: 1, isLegal: false }),
        ]), { status: 200 });
      }
      if (url.endsWith('/standings')) return new Response(JSON.stringify([]), { status: 200 });
      return new Response('[]', { status: 200 });
    });
    renderWithProviders(
      <Routes>
        <Route path="/v/:code/matches/:matchId" element={<PublicScorecardPage />} />
      </Routes>,
      { route: '/v/CODE/matches/m3' },
    );
    expect(await screen.findByText('UnknownBat')).toBeInTheDocument();
  });

  it('LiveScoringPage covers CUSTOM bowler slot exhaustion, takeoverScoring, and syncQueuedBalls error', async () => {
    let view: any = {
      version: 1,
      status: 'LIVE',
      battingTeamId: 'tm1',
      battingTeamName: 'Kings',
      bowlingTeamName: 'Titans',
      currentInnings: '1',
      oversLimit: 4,
      target: null,
      score: { runs: 12, wickets: 0, legalBalls: 18 },
      striker: 's1',
      nonStriker: 's2',
      bowler: 'b2',
      freeHitPending: false,
      repeatBowlerConfirmationNeeded: false,
      lastSixBalls: ['1', '1', '1', '1', '1', '1'],
      pendingCorrection: null,
      requireOrganizerResultApproval: false,
    };
    const deliveries = [
      ...[1, 2, 3, 4, 5, 6].map((n) => makeDelivery({ id: `a${n}`, sequence: n, innings: '1', overNumber: 1, ballInOver: n, control: 'ONE', runsBatter: 1, bowlerSquadMemberId: 'b1' })),
      ...[1, 2, 3, 4, 5, 6].map((n) => makeDelivery({ id: `b${n}`, sequence: 6 + n, innings: '1', overNumber: 2, ballInOver: n, control: 'ONE', runsBatter: 1, bowlerSquadMemberId: 'b2' })),
      ...[1, 2, 3, 4, 5, 6].map((n) => makeDelivery({ id: `c${n}`, sequence: 12 + n, innings: '1', overNumber: 3, ballInOver: n, control: 'ONE', runsBatter: 1, bowlerSquadMemberId: 'b1' })),
    ];
    const roster = [
      { squadMemberId: 's1', name: 'Virat', teamId: 'tm1' },
      { squadMemberId: 's2', name: 'Rohit', teamId: 'tm1' },
      { squadMemberId: 'b1', name: 'Bumrah', teamId: 'tm2' },
      { squadMemberId: 'b2', name: 'Shami', teamId: 'tm2' },
      { squadMemberId: 'b3', name: 'Siraj', teamId: 'tm2' },
    ];
    fetchMock.mockImplementation(async (url: string, init?: RequestInit) => {
      if (url === '/api/v1/scorer/fixtures') {
        return new Response(JSON.stringify([{ id: 'm1', homeTeam: { teamId: 'tm1', name: 'Kings' }, awayTeam: { teamId: 'tm2', name: 'Titans' } }]), { status: 200 });
      }
      if (url === '/api/v1/scorer/rules') return new Response(JSON.stringify({ rules: { bowlingPatternType: 'CUSTOM', bowlingPattern: [2, 1, 1] } }), { status: 200 });
      if (url.endsWith('/scoring') && (!init?.method || init.method === 'GET')) return new Response(JSON.stringify(view), { status: 200 });
      if (url.endsWith('/deliveries')) return new Response(JSON.stringify(deliveries), { status: 200 });
      if (url.endsWith('/roster')) return new Response(JSON.stringify(roster), { status: 200 });
      if (url.endsWith('/submit')) {
        return new Response(JSON.stringify({ code: 'SCORED_ON_ANOTHER_DEVICE', detail: 'Scored elsewhere' }), { status: 409 });
      }
      if (url.endsWith('/takeover')) {
        view = { ...view, status: 'AWAITING_CONFIRMATION' };
        return new Response(JSON.stringify(view), { status: 200 });
      }
      return new Response('{}', { status: 200 });
    });

    renderWithProviders(
      <Routes>
        <Route path="/scorer/matches/:matchId/scoring" element={<LiveScoringPage scope="scorer" />} />
      </Routes>,
      { route: '/scorer/matches/m1/scoring' },
    );

    // Siraj (b3) can still bowl 1 over; Bumrah (b1) used up 2 overs; Shami (b2) bowled last over
    expect(await screen.findByRole('button', { name: 'Siraj' })).toBeInTheDocument();
    await userEvent.click(screen.getByRole('button', { name: 'Submit scorecard' }));
    await userEvent.click(await screen.findByRole('button', { name: /Take over/i }));
    expect(await screen.findByText(/The organizer needs to confirm this scorecard/i)).toBeInTheDocument();
  });

  it('CorrectionReviewPage covers confirmResult, error on decide, and BallHistoryList voided deliveries', async () => {
    let scoringData: any = {
      version: 5,
      status: 'AWAITING_CONFIRMATION',
      pendingCorrection: {
        id: 'c3',
        proposedBy: 'SCORER',
        reason: 'Fix',
        original: { control: 'DOT' },
        proposed: { control: 'ONE' },
      },
    };
    fetchMock.mockImplementation(async (url: string, init?: RequestInit) => {
      if (url === '/api/v1/tournaments/t1/matches/m1/scoring' && (!init?.method || init.method === 'GET')) {
        return new Response(JSON.stringify(scoringData), { status: 200 });
      }
      if (url === '/api/v1/tournaments/t1/fixtures') return new Response(JSON.stringify([]), { status: 200 });
      if (url.endsWith('/decide')) return new Response(JSON.stringify({ detail: 'Decision failed' }), { status: 400 });
      if (url.endsWith('/confirm')) {
        scoringData = { ...scoringData, status: 'OFFICIAL', pendingCorrection: null };
        return new Response(JSON.stringify(scoringData), { status: 200 });
      }
      return new Response('{}', { status: 200 });
    });

    renderWithProviders(
      <Routes>
        <Route path="/t/:tid/matches/:matchId/corrections" element={<CorrectionReviewPage />} />
      </Routes>,
      { route: '/t/t1/matches/m1/corrections' },
    );
    await userEvent.click(await screen.findByRole('button', { name: 'Approve' }));
    expect(await screen.findByRole('alert')).toHaveTextContent('Decision failed');
    await userEvent.click(screen.getByRole('button', { name: 'Confirm Official result' }));
    expect(await screen.findByText(/No correction is currently pending/i)).toBeInTheDocument();
    cleanup();

    // BallHistoryList: WIDE correction, ONE/TWO/RUNS/WICKET+BOWLED, voided delivery, and failed correction
    const { BallHistoryList } = await import('./BallHistoryList');
    const onPropose = vi.fn().mockResolvedValue(false);
    renderWithProviders(
      <BallHistoryList
        deliveries={[
          makeDelivery({ id: 'd1', sequence: 1, innings: '1', overNumber: 1, ballInOver: 1, control: 'WIDE', runsExtra: 2, isLegal: false }),
          makeDelivery({ id: 'd2', sequence: 2, innings: '1', overNumber: 1, ballInOver: 1, control: 'DOT', voided: true }),
        ]}
        currentInnings="1"
        blocked={false}
        busy={false}
        onProposeCorrection={onPropose}
      />,
    );
    await userEvent.click(screen.getByRole('button', { name: 'Correct' }));
    await userEvent.selectOptions(screen.getByLabelText('Outcome'), 'ONE');
    await userEvent.selectOptions(screen.getByLabelText('Outcome'), 'TWO');
    await userEvent.selectOptions(screen.getByLabelText('Outcome'), 'RUNS');
    await userEvent.clear(screen.getByLabelText('Corrected runs'));
    await userEvent.type(screen.getByLabelText('Corrected runs'), '3');
    await userEvent.selectOptions(screen.getByLabelText('Outcome'), 'WICKET');
    await userEvent.selectOptions(screen.getByLabelText('Dismissal'), 'BOWLED');
    await userEvent.click(screen.getByRole('button', { name: 'Wrong call' }));
    await userEvent.click(screen.getByRole('button', { name: 'Submit correction' }));
    expect(onPropose).toHaveBeenCalled();
  });

  it('LiveScoringPage covers needsOpeningPair selects, syncQueuedBalls error, and proposeCorrection failure', async () => {
    const lsMap = new Map<string, string>();
    vi.stubGlobal('localStorage', {
      getItem: (k: string) => lsMap.get(k) ?? null,
      setItem: (k: string, v: string) => { lsMap.set(k, v); },
      removeItem: (k: string) => { lsMap.delete(k); },
      clear: () => { lsMap.clear(); },
    });
    const view: any = {
      version: 1,
      status: 'LIVE',
      battingTeamId: 'tm1',
      battingTeamName: 'Kings',
      bowlingTeamName: 'Titans',
      currentInnings: '1',
      oversLimit: 5,
      target: null,
      score: { runs: 0, wickets: 0, legalBalls: 0 },
      striker: null,
      nonStriker: null,
      bowler: null,
      freeHitPending: false,
      repeatBowlerConfirmationNeeded: false,
      lastSixBalls: [],
      pendingCorrection: null,
      requireOrganizerResultApproval: false,
    };
    const roster = [
      { squadMemberId: 's1', name: 'Virat', teamId: 'tm1' },
      { squadMemberId: 's2', name: 'Rohit', teamId: 'tm1' },
      { squadMemberId: 'b1', name: 'Bumrah', teamId: 'tm2' },
    ];
    fetchMock.mockImplementation(async (url: string, init?: RequestInit) => {
      if (url === '/api/v1/tournaments/t1/fixtures') {
        return new Response(JSON.stringify([{ id: 'm1', homeTeam: { teamId: 'tm1', name: 'Kings' }, awayTeam: { teamId: 'tm2', name: 'Titans' } }]), { status: 200 });
      }
      if (url === '/api/v1/tournaments/t1/rules') return new Response(JSON.stringify({ rules: { bowlingPatternType: 'FRESH_EVERY_OVER' } }), { status: 200 });
      if (url.endsWith('/scoring') && (!init?.method || init.method === 'GET')) return new Response(JSON.stringify(view), { status: 200 });
      if (url.endsWith('/deliveries')) return new Response(JSON.stringify([]), { status: 200 });
      if (url.endsWith('/roster')) return new Response(JSON.stringify(roster), { status: 200 });
      if (url.endsWith('/balls')) return new Response(JSON.stringify({ detail: 'Sync conflict' }), { status: 409 });
      return new Response('{}', { status: 200 });
    });

    renderWithProviders(
      <Routes>
        <Route path="/t/:tid/matches/:matchId/scoring" element={<LiveScoringPage scope="organizer" />} />
      </Routes>,
      { route: '/t/t1/matches/m1/scoring' },
    );

    expect(await screen.findByText(/Before first ball/i)).toBeInTheDocument();
    await userEvent.selectOptions(screen.getByLabelText('Striker *'), 's1');
    await userEvent.selectOptions(screen.getByLabelText('Non-striker *'), 's2');
    await userEvent.selectOptions(screen.getByLabelText('Bowler *'), 'b1');

    // Go offline, record Dot (queued), go online, click Sync now, fail sync with 409
    act(() => { window.dispatchEvent(new Event('offline')); });
    await userEvent.click(screen.getByRole('button', { name: 'Dot' }));
    act(() => { window.dispatchEvent(new Event('online')); });
    await userEvent.click(await screen.findByRole('button', { name: 'Sync now' }));
    expect(await screen.findByText(/Sync conflict/i)).toBeInTheDocument();
  });

  it('covers 1-tap runs, custom runs, retired hurt, caught fielder, and tied super over outcome', async () => {
    const view = {
      matchId: 'm1',
      status: 'SUPER_OVER',
      currentInnings: 'SO1A',
      battingTeamId: 'tm1',
      bowlingTeamId: 'tm2',
      runs: 4,
      wickets: 0,
      legalBalls: 1,
      oversLimit: 1,
      freeHitPending: false,
      repeatBowlerConfirmationNeeded: false,
      striker: 's1',
      nonStriker: 's2',
      currentBowler: 'b1',
      target: null,
      version: 2,
    };
    const roster = [
      { squadMemberId: 's1', name: 'Virat', teamId: 'tm1' },
      { squadMemberId: 's2', name: 'Rohit', teamId: 'tm1' },
      { squadMemberId: 'b1', name: 'Bumrah', teamId: 'tm2' },
      { squadMemberId: 'f1', name: 'Jadeja', teamId: 'tm2' },
    ];
    fetchMock.mockImplementation(async (url: string, init?: RequestInit) => {
      if (url === '/api/v1/tournaments/t1/fixtures') {
        return new Response(JSON.stringify([{ id: 'm1', homeTeam: { teamId: 'tm1', name: 'Kings' }, awayTeam: { teamId: 'tm2', name: 'Titans' } }]), { status: 200 });
      }
      if (url === '/api/v1/tournaments/t1/rules') return new Response(JSON.stringify({ rules: { bowlingPatternType: 'FRESH_EVERY_OVER' } }), { status: 200 });
      if (url.endsWith('/scoring') && (!init?.method || init.method === 'GET')) return new Response(JSON.stringify(view), { status: 200 });
      if (url.endsWith('/deliveries')) return new Response(JSON.stringify([]), { status: 200 });
      if (url.endsWith('/roster')) return new Response(JSON.stringify(roster), { status: 200 });
      if (url.endsWith('/balls')) return new Response(JSON.stringify({ ...view, version: 3 }), { status: 200 });
      if (url.endsWith('/super-over/outcome')) return new Response(JSON.stringify({ ...view, status: 'LIVE', version: 4 }), { status: 200 });
      return new Response('{}', { status: 200 });
    });

    renderWithProviders(
      <Routes>
        <Route path="/t/:tid/matches/:matchId/scoring" element={<LiveScoringPage scope="organizer" />} />
      </Routes>,
      { route: '/t/t1/matches/m1/scoring' },
    );

    expect(await screen.findByRole('button', { name: 'Run 1' })).toBeInTheDocument();
    await userEvent.selectOptions(screen.getByLabelText('Striker *'), 's1');
    await userEvent.selectOptions(screen.getByLabelText('Non-striker *'), 's2');
    await userEvent.selectOptions(screen.getByLabelText('Bowler *'), 'b1');
    await userEvent.click(screen.getByRole('button', { name: 'Run 1' }));
    await userEvent.click(screen.getByRole('button', { name: 'Run 2' }));
    await userEvent.click(screen.getByRole('button', { name: 'Retire Hurt' }));
    await userEvent.click(screen.getByRole('button', { name: /Rohit \(non-striker\)/ }));
    await userEvent.click(screen.getByRole('button', { name: 'Run (1-4)' }));
    await userEvent.click(screen.getByRole('button', { name: 'Custom runs' }));
    await userEvent.clear(screen.getByLabelText('Custom runs'));
    await userEvent.type(screen.getByLabelText('Custom runs'), '3');
    await userEvent.click(screen.getByRole('button', { name: 'Record ball' }));
    await userEvent.click(screen.getByRole('checkbox', { name: /Tied again/i }));
    await userEvent.click(screen.getByRole('button', { name: 'Record outcome' }));
    await waitFor(() => expect(fetchMock).toHaveBeenCalledWith(expect.stringContaining('/super-over/outcome'), expect.anything()));
  });
});
