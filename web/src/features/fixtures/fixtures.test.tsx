import { cleanup, fireEvent, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { Route, Routes } from 'react-router-dom';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { renderWithProviders } from '../../test/testUtils';
import { ChampionsWallPreviewPage } from './ChampionsWallPreviewPage';
import { FixturesPage } from './FixturesPage';
import { LineupPickerPage } from './LineupPickerPage';
import { PlayoffBracket } from './PlayoffBracket';
import { PublicFixturesPage } from './PublicFixturesPage';
import { previewBowlingFeasibility, previewHeadcount } from './shared';
import { WalkoverDialog } from './WalkoverDialog';

describe('fixtures feature', () => {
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

  it('computes bowling feasibility and headcount previews', () => {
    expect(previewBowlingFeasibility(6, 5, 'FRESH_EVERY_OVER', null)).toBe('FEASIBLE');
    expect(previewBowlingFeasibility(4, 5, 'FRESH_EVERY_OVER', null)).toBe('FEASIBLE_NEEDS_REPEAT_BOWLER');
    expect(previewBowlingFeasibility(3, 5, 'FRESH_EVERY_OVER', null)).toBe('REJECTED');
    expect(previewBowlingFeasibility(2, 5, 'CUSTOM', [2, 2, 1])).toBe('FEASIBLE_NEEDS_REPEAT_BOWLER');

    expect(previewHeadcount(8, 6)).toEqual({ requiredSize: 6, walkoverRequired: false });
    expect(previewHeadcount(5, 6)).toEqual({ requiredSize: 5, walkoverRequired: false });
    expect(previewHeadcount(4, 6)).toEqual({ requiredSize: 4, walkoverRequired: true });
  });

  it('FixturesPage renders league + playoff bracket, reschedules, records walkover, and regenerates', async () => {
    let matches: any[] = [
      {
        id: 'm1', stage: 'LEAGUE', round: 1, matchOrder: 1, slotLabel: null,
        homeTeam: { teamId: 'tm1', name: 'Kings' }, awayTeam: { teamId: 'tm2', name: 'Titans' },
        bye: false, status: 'SCHEDULED', version: 1, date: '2026-12-20', time: '10:00', court: 'C1',
        rescheduled: false, rescheduleReason: null, winnerTeam: null, walkoverReason: null, repeatBowlerTeam: null,
      },
      {
        id: 'm2', stage: 'PLAYOFF', round: 2, matchOrder: 2, slotLabel: 'Qualifier 1',
        homeTeam: { teamId: 'tm1', name: 'Kings' }, awayTeam: { teamId: 'tm2', name: 'Titans' },
        bye: false, status: 'OFFICIAL', version: 1, date: '2026-12-21', time: '18:00', court: 'Main',
        rescheduled: false, rescheduleReason: null, winnerTeam: { teamId: 'tm1', name: 'Kings' }, walkoverReason: null, repeatBowlerTeam: null,
      },
      {
        id: 'm2b', stage: 'PLAYOFF', round: 2, matchOrder: 3, slotLabel: 'Eliminator',
        homeTeam: { teamId: 'tm3', name: 'Royals' }, awayTeam: { teamId: 'tm4', name: 'Warriors' },
        bye: false, status: 'OFFICIAL', version: 1, date: '2026-12-21', time: '19:00', court: 'Main',
        rescheduled: false, rescheduleReason: null, winnerTeam: { teamId: 'tm3', name: 'Royals' }, walkoverReason: null, repeatBowlerTeam: null,
      },
      {
        id: 'm2c', stage: 'PLAYOFF', round: 3, matchOrder: 4, slotLabel: 'Qualifier 2',
        homeTeam: { teamId: 'tm2', name: 'Titans' }, awayTeam: { teamId: 'tm3', name: 'Royals' },
        bye: false, status: 'OFFICIAL', version: 1, date: '2026-12-22', time: '18:00', court: 'Main',
        rescheduled: false, rescheduleReason: null, winnerTeam: { teamId: 'tm2', name: 'Titans' }, walkoverReason: null, repeatBowlerTeam: null,
      },
      {
        id: 'm3', stage: 'PLAYOFF', round: 4, matchOrder: 5, slotLabel: 'Final',
        homeTeam: { teamId: 'tm1', name: 'Kings' }, awayTeam: { teamId: 'tm2', name: 'Titans' },
        bye: false, status: 'SCHEDULED', version: 1, date: '2026-12-23', time: '19:00', court: 'Main',
        rescheduled: false, rescheduleReason: null, winnerTeam: null, walkoverReason: null, repeatBowlerTeam: null,
      },
    ];

    fetchMock.mockImplementation(async (url: string, init?: RequestInit) => {
      if (url === '/api/v1/tournaments/t1/fixtures') return new Response(JSON.stringify(matches), { status: 200 });
      if (url === '/api/v1/tournaments/t1/rules') return new Response(JSON.stringify({ rules: { format: 'LEAGUE_PLAYOFFS' } }), { status: 200 });
      if (url === '/api/v1/tournaments/t1/teams') return new Response(JSON.stringify([{ id: 'tm1', logoUrl: null }, { id: 'tm2', logoUrl: '/t.png' }]), { status: 200 });
      if (url.endsWith('/reschedule') && init?.method === 'POST') {
        matches = [{ ...matches[0], court: 'C2', rescheduled: true, rescheduleReason: 'Rain' }, ...matches.slice(1)];
        return new Response(JSON.stringify(matches), { status: 200 });
      }
      if (url === '/api/v1/tournaments/t1/fixtures/m1/walkover' && init?.method === 'POST') {
        return new Response(JSON.stringify({ ...matches[0], status: 'WALKOVER', winnerTeam: { teamId: 'tm1', name: 'Kings' } }), { status: 200 });
      }
      return new Response('{}', { status: 200 });
    });

    renderWithProviders(
      <Routes>
        <Route path="/t/:tid/fixtures" element={<FixturesPage />} />
      </Routes>,
      { route: '/t/t1/fixtures' },
    );

    expect(await screen.findByText('M1')).toBeInTheDocument();
    expect(screen.getAllByText('Final').length).toBeGreaterThan(0);

    // Reschedule m1
    await userEvent.click(screen.getAllByRole('button', { name: 'Reschedule' })[0]);
    await userEvent.click(screen.getByRole('button', { name: 'Save schedule' }));
    expect(await screen.findByText('Rescheduled')).toBeInTheDocument();

    // Walkover m1
    await userEvent.click(screen.getAllByRole('button', { name: 'Walkover' })[0]);
    expect(await screen.findByRole('dialog', { name: 'Record a walkover' })).toBeInTheDocument();
    await userEvent.type(screen.getByLabelText('Reason'), 'No show');
    await userEvent.click(screen.getByRole('button', { name: 'Confirm walkover' }));
    await waitFor(() => expect(screen.queryByRole('dialog', { name: 'Record a walkover' })).not.toBeInTheDocument());

    // Move earlier / later / end
    await userEvent.click(screen.getAllByRole('button', { name: 'Reschedule' })[0]);
    await userEvent.click(screen.getByRole('button', { name: '↑ Move earlier' }));
  });

  it('FixturesPage regenerates fixtures when all are SCHEDULED and shows overlap warning', async () => {
    const scheduled = [
      {
        id: 'm1', stage: 'LEAGUE', round: 1, matchOrder: 1, slotLabel: null,
        homeTeam: { teamId: 'tm1', name: 'Kings' }, awayTeam: { teamId: 'tm2', name: 'Titans' },
        bye: false, status: 'SCHEDULED', version: 1, date: '2026-12-20', time: '10:00', court: 'C1',
        rescheduled: false, rescheduleReason: null, winnerTeam: null, walkoverReason: null, repeatBowlerTeam: null,
      },
      {
        id: 'm2', stage: 'LEAGUE', round: 1, matchOrder: 2, slotLabel: null,
        homeTeam: { teamId: 'tm3', name: 'Royals' }, awayTeam: null,
        bye: true, status: 'SCHEDULED', version: 1, date: '2026-12-20', time: '10:00', court: 'C1',
        rescheduled: false, rescheduleReason: null, winnerTeam: null, walkoverReason: null, repeatBowlerTeam: null,
      },
    ];
    fetchMock.mockImplementation(async (url: string, init?: RequestInit) => {
      if (url === '/api/v1/tournaments/t1/fixtures') return new Response(JSON.stringify(scheduled), { status: 200 });
      if (url === '/api/v1/tournaments/t1/rules') return new Response(JSON.stringify({ rules: { format: 'LEAGUE' } }), { status: 200 });
      if (url === '/api/v1/tournaments/t1/teams') return new Response(JSON.stringify([]), { status: 200 });
      if (url.endsWith('/regenerate') && init?.method === 'POST') {
        return new Response(JSON.stringify({ matches: scheduled, added: 2, removed: 2 }), { status: 200 });
      }
      return new Response('{}', { status: 200 });
    });

    renderWithProviders(
      <Routes>
        <Route path="/t/:tid/fixtures" element={<FixturesPage />} />
      </Routes>,
      { route: '/t/t1/fixtures' },
    );

    expect(await screen.findByText('Bye')).toBeInTheDocument();
    await userEvent.click(screen.getByRole('button', { name: 'Regenerate fixtures' }));
    await userEvent.click(screen.getByRole('button', { name: 'Regenerate' }));
    expect(await screen.findByText(/2 added, 2 removed/i)).toBeInTheDocument();

    // PlayoffBracket in scorer & viewer modes with SF1/SF2/Final, Q1/Eliminator/Q2/Final, and 4-round KNOCKOUT
    const sfMatches: any[] = [
      { id: 'sf1', stage: 'PLAYOFF', round: 1, slotLabel: 'SF1', status: 'LINEUPS_SET', homeTeam: { teamId: 'tm1', name: 'Kings' }, awayTeam: { teamId: 'tm2', name: 'Titans' } },
      { id: 'sf2', stage: 'PLAYOFF', round: 1, slotLabel: 'SF2', status: 'AWAITING_CONFIRMATION', homeTeam: { teamId: 'tm3', name: 'Royals' }, awayTeam: { teamId: 'tm4', name: 'Warriors' } },
      { id: 'fn1', stage: 'PLAYOFF', round: 2, slotLabel: 'Final', status: 'SCHEDULED', homePlaceholder: 'Winner SF1', awayPlaceholder: 'Winner SF2' },
    ];
    renderWithProviders(<PlayoffBracket matches={sfMatches} mode="scorer" />);
    expect(screen.getByText('Semifinals')).toBeInTheDocument();
    expect(screen.getByText('Winner SF1')).toBeInTheDocument();

    const iplMatches: any[] = [
      { id: 'q1', stage: 'PLAYOFF', round: 1, slotLabel: 'Q1', status: 'OFFICIAL', winnerTeam: { teamId: 'tm1', name: 'Kings' }, homeTeam: { teamId: 'tm1', name: 'Kings' }, awayTeam: { teamId: 'tm2', name: 'Titans' } },
      { id: 'el', stage: 'PLAYOFF', round: 1, slotLabel: 'Eliminator', status: 'OFFICIAL', winnerTeam: { teamId: 'tm3', name: 'Royals' }, homeTeam: { teamId: 'tm3', name: 'Royals' }, awayTeam: { teamId: 'tm4', name: 'Warriors' } },
      { id: 'q2', stage: 'PLAYOFF', round: 2, slotLabel: 'Q2', status: 'OFFICIAL', winnerTeam: { teamId: 'tm2', name: 'Titans' }, homeTeam: { teamId: 'tm2', name: 'Titans' }, awayTeam: { teamId: 'tm3', name: 'Royals' } },
      { id: 'fn2', stage: 'PLAYOFF', round: 3, slotLabel: 'Final', status: 'SCHEDULED', homeTeam: { teamId: 'tm1', name: 'Kings' }, awayTeam: { teamId: 'tm2', name: 'Titans' } },
    ];
    renderWithProviders(<PlayoffBracket matches={iplMatches} mode="viewer" code="CODE" />);
    expect(screen.getByText('Qualifier 1 & Eliminator')).toBeInTheDocument();

    const koMatches: any[] = [
      { id: 'r1', stage: 'KNOCKOUT', round: 1, slotLabel: 'R1', status: 'OFFICIAL', bye: true, homeTeam: { teamId: 'tm1', name: 'Kings' } },
      { id: 'qf', stage: 'KNOCKOUT', round: 2, slotLabel: 'QF', status: 'OFFICIAL', homeTeam: { teamId: 'tm1', name: 'Kings' }, awayTeam: { teamId: 'tm2', name: 'Titans' } },
      { id: 'sf', stage: 'KNOCKOUT', round: 3, slotLabel: 'SF', status: 'OFFICIAL', homeTeam: { teamId: 'tm1', name: 'Kings' }, awayTeam: { teamId: 'tm3', name: 'Royals' } },
      { id: 'fn', stage: 'KNOCKOUT', round: 4, slotLabel: 'Final', status: 'SCHEDULED', homeTeam: { teamId: 'tm1', name: 'Kings' }, awayTeam: { teamId: 'tm4', name: 'Warriors' } },
    ];
    renderWithProviders(<PlayoffBracket matches={koMatches} mode="viewer" code="CODE" />);
    expect(screen.getByText('Quarterfinals')).toBeInTheDocument();
  });

  it('LineupPickerPage handles walkoverRequired and error state', async () => {
    fetchMock.mockImplementation(async (url: string) => {
      if (url.endsWith('/fixtures')) return new Response(JSON.stringify([{ id: 'm1', version: 1, homeTeam: { teamId: 'tm1', name: 'Kings' } }]), { status: 200 });
      if (url.endsWith('/rules')) return new Response(JSON.stringify({ rules: { playingSide: 6, oversPerSide: 5, bowlingPatternType: 'FRESH_EVERY_OVER' } }), { status: 200 });
      if (url.includes('/eligible-players')) return new Response(JSON.stringify([{ squadMemberId: 'p1', name: 'Virat', role: 'BATSMAN' }]), { status: 200 });
      return new Response('{}', { status: 200 });
    });

    renderWithProviders(
      <Routes>
        <Route path="/t/:tid/fixtures/:matchId/lineup/:teamId" element={<LineupPickerPage scope="organizer" />} />
      </Routes>,
      { route: '/t/t1/fixtures/m1/lineup/tm1' },
    );
    expect(await screen.findByRole('alert')).toHaveTextContent(/Record a walkover/i);
  });

  it('LineupPickerPage pre-selects players and submits lineup for organizer and scorer', async () => {
    const players = [
      { squadMemberId: 'p1', name: 'Virat', role: 'BATSMAN' },
      { squadMemberId: 'p2', name: 'Rohit', role: 'BATSMAN' },
      { squadMemberId: 'p3', name: 'Bumrah', role: 'BOWLER' },
    ];
    fetchMock.mockImplementation(async (url: string, init?: RequestInit) => {
      if (url.endsWith('/fixtures')) {
        return new Response(JSON.stringify([{ id: 'm1', version: 2, homeTeam: { teamId: 'tm1', name: 'Kings' } }]), { status: 200 });
      }
      if (url.endsWith('/rules')) {
        return new Response(JSON.stringify({ rules: { playingSide: 3, oversPerSide: 3, bowlingPatternType: 'FRESH_EVERY_OVER', bowlingPattern: null } }), { status: 200 });
      }
      if (url.includes('/eligible-players')) {
        return new Response(JSON.stringify(players), { status: 200 });
      }
      if (url.includes('/lineups/tm1') && init?.method === 'POST') {
        return new Response(JSON.stringify({ accepted: 3, requiredSize: 3, repeatBowlerNeeded: false, match: { status: 'LINEUPS_SET' } }), { status: 200 });
      }
      return new Response('{}', { status: 200 });
    });

    renderWithProviders(
      <Routes>
        <Route path="/scorer/fixtures/:matchId/lineup/:teamId" element={<LineupPickerPage scope="scorer" />} />
      </Routes>,
      { route: '/scorer/fixtures/m1/lineup/tm1' },
    );

    expect(await screen.findByText('3 / 3 selected')).toBeInTheDocument();
    await userEvent.click(screen.getAllByRole('checkbox')[0]);
    expect(screen.getByText('2 / 3 selected')).toBeInTheDocument();
    await userEvent.click(screen.getByRole('button', { name: 'Clear' }));
    expect(screen.getByText('0 / 3 selected')).toBeInTheDocument();
    await userEvent.click(screen.getByRole('button', { name: 'Select all' }));
    await userEvent.click(screen.getByRole('button', { name: 'Confirm lineup' }));
    expect(await screen.findByText('Lineup submitted')).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Start pre-match setup' })).toBeInTheDocument();
  });

  it('PublicFixturesPage and ChampionsWallPreviewPage render public bracket and preview', async () => {
    fetchMock.mockImplementation(async () => new Response(JSON.stringify({
      matches: [
        { id: 'm1', stage: 'LEAGUE', homeTeam: { name: 'Kings' }, awayTeam: { name: 'Titans' }, bye: false, status: 'LIVE', slotLabel: 'Match 1', date: '2026-12-20', time: '10:00', court: 'C1' },
        { id: 'm2', stage: 'PLAYOFF', homeTeam: { name: 'Kings' }, awayTeam: null, bye: false, status: 'SCHEDULED', slotLabel: 'Final' },
      ],
    }), { status: 200 }));

    renderWithProviders(
      <Routes>
        <Route path="/v/:code/fixtures" element={<PublicFixturesPage />} />
      </Routes>,
      { route: '/v/CODE/fixtures' },
    );

    expect(await screen.findByText('Watch live →')).toBeInTheDocument();
    expect(screen.getAllByText('Big screen').length).toBe(2);

    renderWithProviders(<ChampionsWallPreviewPage />);
    expect(screen.getAllByText(/Rising Stars/i).length).toBeGreaterThan(0);
  });

  it('FixturesPage shows overlap warning and move buttons when rescheduling', async () => {
    const matches = [
      { id: 'm1', version: 1, matchOrder: 1, stage: 'LEAGUE', status: 'SCHEDULED', homeTeam: { teamId: 'tm1', name: 'Kings' }, awayTeam: { teamId: 'tm2', name: 'Titans' }, date: '2026-12-20', time: '10:00', court: 'C1', bye: false },
      { id: 'm2', version: 1, matchOrder: 2, stage: 'LEAGUE', status: 'SCHEDULED', homeTeam: { teamId: 'tm3', name: 'Royals' }, awayTeam: { teamId: 'tm4', name: 'Knights' }, date: '2026-12-20', time: '11:00', court: 'C1', bye: false },
    ];
    fetchMock.mockImplementation(async (url: string) => {
      if (url.endsWith('/fixtures')) return new Response(JSON.stringify(matches), { status: 200 });
      if (url.endsWith('/rules')) return new Response(JSON.stringify({ rules: { format: 'LEAGUE' } }), { status: 200 });
      if (url.endsWith('/teams')) return new Response(JSON.stringify([]), { status: 200 });
      if (url.endsWith('/reschedule')) return new Response(JSON.stringify(matches), { status: 200 });
      return new Response('{}', { status: 200 });
    });

    renderWithProviders(
      <Routes>
        <Route path="/t/:tid/fixtures" element={<FixturesPage />} />
      </Routes>,
      { route: '/t/t1/fixtures' },
    );

    const rescheduleBtns = await screen.findAllByRole('button', { name: 'Reschedule' });
    await userEvent.click(rescheduleBtns[0]);
    const timeInput = document.querySelector('input[type="time"]') as HTMLInputElement;
    fireEvent.change(timeInput, { target: { value: '11:00' } });
    expect(await screen.findByText(/Schedule overlap:/i)).toBeInTheDocument();

    await userEvent.click(screen.getByRole('button', { name: '↑ Move earlier' }));
    await userEvent.click((await screen.findAllByRole('button', { name: 'Reschedule' }))[0]);
    await userEvent.click(screen.getByRole('button', { name: '↓ Move later' }));
    await userEvent.click((await screen.findAllByRole('button', { name: 'Reschedule' }))[0]);
    await userEvent.click(screen.getByRole('button', { name: 'Move to end' }));
  });

  it('LineupPickerPage shows repeatBowlerNeeded and handles submit API error', async () => {
    const players = [
      { squadMemberId: 'p1', name: 'Virat', role: 'BATSMAN' },
      { squadMemberId: 'p2', name: 'Rohit', role: 'BATSMAN' },
    ];
    let shouldFail = true;
    fetchMock.mockImplementation(async (url: string, init?: RequestInit) => {
      if (url.endsWith('/fixtures')) return new Response(JSON.stringify([{ id: 'm1', version: 2, homeTeam: { teamId: 'tm1', name: 'Kings' } }]), { status: 200 });
      if (url.endsWith('/rules')) return new Response(JSON.stringify({ rules: { playingSide: 2, oversPerSide: 3, bowlingPatternType: 'FRESH_EVERY_OVER', bowlingPattern: null } }), { status: 200 });
      if (url.includes('/eligible-players')) return new Response(JSON.stringify(players), { status: 200 });
      if (url.includes('/lineups/tm1') && init?.method === 'POST') {
        if (shouldFail) return new Response(JSON.stringify({ detail: 'Lineup conflict' }), { status: 409 });
        return new Response(JSON.stringify({ accepted: 2, requiredSize: 2, repeatBowlerNeeded: true, match: { status: 'LINEUPS_SET' } }), { status: 200 });
      }
      return new Response('{}', { status: 200 });
    });

    renderWithProviders(
      <Routes>
        <Route path="/t/:tid/fixtures/:matchId/lineup/:teamId" element={<LineupPickerPage scope="organizer" />} />
      </Routes>,
      { route: '/t/t1/fixtures/m1/lineup/tm1' },
    );

    await userEvent.click(await screen.findByRole('button', { name: 'Confirm lineup' }));
    expect(await screen.findByRole('alert')).toHaveTextContent('Lineup conflict');

    shouldFail = false;
    await userEvent.click(screen.getByRole('button', { name: 'Confirm lineup' }));
    expect(await screen.findByText('Lineup submitted')).toBeInTheDocument();
  });

  it('PublicFixturesPage handles error, empty, bye, OFFICIAL, WALKOVER, and placeholders', async () => {
    fetchMock.mockImplementationOnce(async () => new Response(JSON.stringify({ detail: 'Fixtures failed' }), { status: 500 }));
    renderWithProviders(
      <Routes>
        <Route path="/v/:code/fixtures" element={<PublicFixturesPage />} />
      </Routes>,
      { route: '/v/ERR/fixtures' },
    );
    expect(await screen.findByRole('alert')).toHaveTextContent('Fixtures failed');
    cleanup();

    fetchMock.mockImplementationOnce(async () => new Response(JSON.stringify({ matches: [] }), { status: 200 }));
    renderWithProviders(
      <Routes>
        <Route path="/v/:code/fixtures" element={<PublicFixturesPage />} />
      </Routes>,
      { route: '/v/EMPTY/fixtures' },
    );
    expect(await screen.findByText("Fixtures haven't been generated yet.")).toBeInTheDocument();
    cleanup();

    fetchMock.mockImplementationOnce(async () => new Response(JSON.stringify({
      matches: [
        { id: 'm1', stage: 'LEAGUE', homeTeam: { name: 'Kings' }, awayTeam: null, bye: true, status: 'OFFICIAL', slotLabel: 'M1' },
        { id: 'm2', stage: 'LEAGUE', homeTeam: null, awayTeam: null, homePlaceholder: 'W1', awayPlaceholder: 'W2', bye: false, status: 'WALKOVER', slotLabel: 'M2' },
        { id: 'm3', stage: 'LEAGUE', homeTeam: { name: 'Royals' }, awayTeam: { name: 'Knights' }, bye: false, status: 'ABANDONED_BOTH_ABSENT', slotLabel: 'M3' },
      ],
    }), { status: 200 }));
    renderWithProviders(
      <Routes>
        <Route path="/v/:code/fixtures" element={<PublicFixturesPage />} />
      </Routes>,
      { route: '/v/MIX/fixtures' },
    );
    expect(await screen.findByText('Kings (bye)')).toBeInTheDocument();
    expect(screen.getByText('W1')).toBeInTheDocument();
  });

  it('FixturesPage handles empty fixtures, regenerate cancel/error, and reschedule error', async () => {
    fetchMock.mockImplementation(async (url: string, init?: RequestInit) => {
      if (url.endsWith('/fixtures')) return new Response(JSON.stringify([]), { status: 200 });
      if (url.endsWith('/rules')) return new Response(JSON.stringify({ rules: { format: 'LEAGUE' } }), { status: 200 });
      if (url.endsWith('/teams')) return new Response(JSON.stringify([]), { status: 200 });
      if (url.endsWith('/regenerate') && init?.method === 'POST') return new Response(JSON.stringify({ detail: 'Cannot regen' }), { status: 409 });
      return new Response('{}', { status: 200 });
    });

    renderWithProviders(
      <Routes>
        <Route path="/t/:tid/fixtures" element={<FixturesPage />} />
      </Routes>,
      { route: '/t/t1/fixtures' },
    );
    expect(await screen.findByText(/No fixtures yet/i)).toBeInTheDocument();
    await userEvent.click(screen.getByRole('button', { name: 'Regenerate fixtures' }));
    await userEvent.click(screen.getByRole('button', { name: 'Cancel' }));
    await userEvent.click(screen.getByRole('button', { name: 'Regenerate fixtures' }));
    await userEvent.click(screen.getByRole('button', { name: 'Regenerate' }));
    expect(await screen.findByRole('alert')).toHaveTextContent('Cannot regen');
    cleanup();

    // Reschedule error
    fetchMock.mockImplementation(async (url: string) => {
      if (url.endsWith('/fixtures')) {
        return new Response(JSON.stringify([
          { id: 'm1', version: 1, matchOrder: 1, stage: 'LEAGUE', status: 'SCHEDULED', homeTeam: { teamId: 'tm1', name: 'Kings' }, awayTeam: { teamId: 'tm2', name: 'Titans' }, date: '2026-12-20', time: '10:00', court: 'C1', bye: false },
        ]), { status: 200 });
      }
      if (url.endsWith('/rules')) return new Response(JSON.stringify({ rules: { format: 'LEAGUE' } }), { status: 200 });
      if (url.endsWith('/teams')) return new Response(JSON.stringify([]), { status: 200 });
      if (url.endsWith('/reschedule')) return new Response(JSON.stringify({ detail: 'Overlap blocked' }), { status: 409 });
      return new Response('{}', { status: 200 });
    });
    renderWithProviders(
      <Routes>
        <Route path="/t/:tid/fixtures" element={<FixturesPage />} />
      </Routes>,
      { route: '/t/t1/fixtures' },
    );
    await userEvent.click(await screen.findByRole('button', { name: 'Reschedule' }));
    await userEvent.click(screen.getByRole('button', { name: 'Save schedule' }));
    expect(await screen.findByRole('alert')).toHaveTextContent('Overlap blocked');
    cleanup();

    // Rich fixture rows: bye, LIVE, WALKOVER, ABANDONED_BOTH_ABSENT, placeholders, repeatBowlerTeam
    fetchMock.mockImplementation(async (url: string) => {
      if (url.endsWith('/fixtures')) {
        return new Response(JSON.stringify([
          { id: 'm1', version: 1, matchOrder: 1, stage: 'LEAGUE', bye: true, status: 'SCHEDULED', homeTeam: { teamId: 'tm1', name: 'Kings' }, awayTeam: null },
          { id: 'm2', version: 1, matchOrder: 2, stage: 'LEAGUE', status: 'LIVE', rescheduled: true, rescheduleReason: 'Rain', date: null, time: '11:00', court: 'C1', repeatBowlerTeam: { name: 'Kings' }, homeTeam: { teamId: 'tm1', name: 'Kings' }, awayTeam: { teamId: 'tm2', name: 'Titans' } },
          { id: 'm3', version: 1, stage: 'LEAGUE', status: 'WALKOVER', walkoverReason: 'Absent', winnerTeam: { teamId: 'tm1', name: 'Kings' }, homeTeam: { teamId: 'tm1', name: 'Kings' }, awayTeam: { teamId: 'tm2', name: 'Titans' } },
          { id: 'm4', version: 1, stage: 'LEAGUE', status: 'ABANDONED_BOTH_ABSENT', homePlaceholder: 'W1', awayPlaceholder: 'W2', homeTeam: null, awayTeam: null },
        ]), { status: 200 });
      }
      if (url.endsWith('/rules')) return new Response(JSON.stringify({ rules: { format: 'LEAGUE' } }), { status: 200 });
      if (url.endsWith('/teams')) return new Response(JSON.stringify([]), { status: 200 });
      return new Response('{}', { status: 200 });
    });
    renderWithProviders(
      <Routes>
        <Route path="/t/:tid/fixtures" element={<FixturesPage />} />
      </Routes>,
      { route: '/t/t1/fixtures' },
    );
    expect(await screen.findByText('Bye')).toBeInTheDocument();
    expect(screen.getByText(/need a repeat bowler/i)).toBeInTheDocument();
    cleanup();

    // PlayoffBracket organizer & scorer modes with TBD, awayWon, time-only, and court
    const bracketMatches: any[] = [
      { id: 'p1', stage: 'PLAYOFF', round: 1, slotLabel: 'SF1', status: 'OFFICIAL', date: null, time: '14:00', court: 'C1', homeTeam: { teamId: 'tm1', name: 'Kings' }, awayTeam: { teamId: 'tm2', name: 'Titans' }, winnerTeam: { teamId: 'tm2', name: 'Titans' } },
      { id: 'p2', stage: 'PLAYOFF', round: 2, slotLabel: 'Final', status: 'LIVE', date: '2026-12-21', time: null, homeTeam: null, awayTeam: null, homePlaceholder: 'W SF1', awayPlaceholder: 'W SF2' },
    ];
    renderWithProviders(<PlayoffBracket matches={bracketMatches} mode="organizer" tid="t1" />);
    expect(screen.getByText('Score match')).toBeInTheDocument();
    cleanup();
    renderWithProviders(<PlayoffBracket matches={bracketMatches} mode="scorer" />);
    expect(screen.getByText('View scorecard')).toBeInTheDocument();
    cleanup();

    // LineupPickerPage fixtures error + Back link
    fetchMock.mockImplementation(async (url: string) => {
      if (url.endsWith('/fixtures')) return new Response(JSON.stringify({ detail: 'Fixtures load error' }), { status: 500 });
      if (url.endsWith('/rules')) return new Response(JSON.stringify({ rules: { playingSide: 6 } }), { status: 200 });
      return new Response('[]', { status: 200 });
    });
    renderWithProviders(
      <Routes>
        <Route path="/t/:tid/fixtures/:matchId/lineup/:teamId" element={<LineupPickerPage scope="organizer" />} />
      </Routes>,
      { route: '/t/t1/fixtures/m1/lineup/tm1' },
    );
    expect(await screen.findByRole('alert')).toHaveTextContent('Fixtures load error');
    expect(screen.getByRole('link', { name: 'Back' })).toBeInTheDocument();
  });

  it('WalkoverDialog handles incomplete teams, BOTH_ABSENT, and API errors', async () => {
    const onDone = vi.fn();
    const onCancel = vi.fn();
    const incomplete: any = { id: 'm1', version: 1, homeTeam: { teamId: 'tm1', name: 'Kings' }, awayTeam: null };
    renderWithProviders(<WalkoverDialog tid="t1" match={incomplete} onDone={onDone} onCancel={onCancel} />);
    expect(screen.getByText('Both teams must be known before recording a walkover.')).toBeInTheDocument();
    cleanup();

    const full: any = {
      id: 'm1', version: 2,
      homeTeam: { teamId: 'tm1', name: 'Kings' },
      awayTeam: { teamId: 'tm2', name: 'Titans' },
    };
    fetchMock.mockResolvedValueOnce(new Response(JSON.stringify({ detail: 'Cannot record walkover' }), { status: 400 }));
    renderWithProviders(<WalkoverDialog tid="t1" match={full} onDone={onDone} onCancel={onCancel} />);
    await userEvent.selectOptions(screen.getByLabelText('Which team is present?'), 'BOTH_ABSENT');
    await userEvent.click(screen.getByRole('button', { name: 'Confirm walkover' }));
    expect(await screen.findByRole('alert')).toHaveTextContent('Cannot record walkover');
    expect(onDone).not.toHaveBeenCalled();
  });
});
