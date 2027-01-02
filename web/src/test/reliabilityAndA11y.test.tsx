import { act, fireEvent, render, renderHook, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { Modal } from '../shared/ui/Modal';
import { OfflineScoringNotice } from '../features/scoring/OfflineScoringNotice';
import { useOfflineBallSync } from '../features/scoring/useOfflineBallSync';
import { writeOfflineQueue, readOfflineQueue } from '../features/scoring/offlineBallQueue';
import { useRulesPreview } from '../features/setup/useRulesPreview';
import { AdminTournamentReadOnly } from '../features/admin/AdminTournamentReadOnly';
import { renderWithProviders } from './testUtils';
import type { Rules } from '../api';

function makeRules(overrides: Partial<Rules> = {}): Rules {
  return {
    format: 'LEAGUE',
    roundRobin: 'SINGLE',
    teamCount: 6,
    squadSize: 8,
    playingSide: 8,
    oversPerSide: 5,
    bowlingPatternType: 'FRESH_EVERY_OVER',
    ...overrides,
  } as Rules;
}

describe('Modal keyboard accessibility', () => {
  it('opens, handles Escape and backdrop click, ignores Escape when busy or non-dismissable, and restores focus', async () => {
    const onClose = vi.fn();
    function Harness({ busy = false, dismissable = true }: { busy?: boolean; dismissable?: boolean }) {
      return (
        <div>
          <button type="button" data-testid="trigger">Open</button>
          <Modal title="Test modal" busy={busy} dismissable={dismissable} onClose={onClose}>
            <button type="button" autoFocus>Inside</button>
          </Modal>
        </div>
      );
    }

    const { rerender, unmount } = render(<Harness />);
    const trigger = screen.getByTestId('trigger');
    trigger.focus();

    // Non-dismissable ignores cancel & backdrop click
    rerender(<Harness dismissable={false} />);
    const dialog = screen.getByRole('dialog', { name: 'Test modal' });
    fireEvent(dialog, new Event('cancel', { cancelable: true }));
    fireEvent.click(dialog);
    expect(onClose).not.toHaveBeenCalled();

    // Busy ignores cancel & backdrop click
    rerender(<Harness busy={true} dismissable={true} />);
    fireEvent(dialog, new Event('cancel', { cancelable: true }));
    fireEvent.click(dialog);
    expect(onClose).not.toHaveBeenCalled();

    // Dismissable & not busy calls onClose on cancel and backdrop click
    rerender(<Harness busy={false} dismissable={true} />);
    fireEvent(dialog, new Event('cancel', { cancelable: true }));
    expect(onClose).toHaveBeenCalledTimes(1);
    fireEvent.click(screen.getByRole('button', { name: 'Inside' }));
    expect(onClose).toHaveBeenCalledTimes(1);
    fireEvent.click(dialog);
    expect(onClose).toHaveBeenCalledTimes(2);

    unmount();
  });

  it('restores focus to the opener when unmounted', () => {
    const trigger = document.createElement('button');
    trigger.textContent = 'Launcher';
    document.body.appendChild(trigger);
    trigger.focus();
    expect(document.activeElement).toBe(trigger);

    const { unmount } = render(
      <Modal title="Focus restore" onClose={() => {}}>
        <button type="button" autoFocus>Modal action</button>
      </Modal>,
    );
    unmount();
    expect(document.activeElement).toBe(trigger);
    trigger.remove();
  });
});

describe('OfflineScoringNotice queue protection', () => {
  it('renders nothing when online with no queued balls or notice', () => {
    const { container } = render(
      <OfflineScoringNotice online count={0} notice={null} syncing={false} onSync={vi.fn()} onDiscard={vi.fn()} />,
    );
    expect(container.firstChild).toBeNull();
  });

  it('requires confirmation showing unsaved count before discarding and allows keeping deliveries', async () => {
    const onDiscard = vi.fn();
    const onSync = vi.fn();
    render(
      <OfflineScoringNotice
        online
        count={3}
        notice="Sync paused"
        syncing={false}
        onSync={onSync}
        onDiscard={onDiscard}
      />,
    );

    expect(screen.getByText(/3 balls not saved yet/i)).toBeVisible();
    await userEvent.click(screen.getByRole('button', { name: 'Sync now' }));
    expect(onSync).toHaveBeenCalledTimes(1);

    await userEvent.click(screen.getByRole('button', { name: 'Discard queue' }));
    expect(await screen.findByRole('dialog', { name: 'Discard unsaved deliveries?' })).toBeVisible();
    expect(screen.getByText(/3 unsaved balls/i)).toBeVisible();

    await userEvent.click(screen.getByRole('button', { name: 'Keep deliveries' }));
    expect(onDiscard).not.toHaveBeenCalled();

    await userEvent.click(screen.getByRole('button', { name: 'Discard queue' }));
    fireEvent(screen.getByRole('dialog', { name: 'Discard unsaved deliveries?' }), new Event('cancel', { cancelable: true }));
    expect(onDiscard).not.toHaveBeenCalled();

    await userEvent.click(screen.getByRole('button', { name: 'Discard queue' }));
    await userEvent.click(screen.getByRole('button', { name: 'Discard unsaved deliveries' }));
    expect(onDiscard).toHaveBeenCalledTimes(1);
  });

  it('disables Sync now when offline', () => {
    render(
      <OfflineScoringNotice online={false} count={1} notice={null} syncing={false} onSync={vi.fn()} onDiscard={vi.fn()} />,
    );
    expect(screen.getByText(/Offline mode/i)).toBeVisible();
    expect(screen.getByText(/1 ball not saved yet/i)).toBeVisible();
    expect(screen.getByRole('button', { name: 'Sync now' })).toBeDisabled();
  });
});

describe('useOfflineBallSync resilience', () => {
  const fetchMock = vi.fn();
  const base = '/api/v1/tournaments/t1/matches/m1';
  let store: Map<string, string>;

  beforeEach(() => {
    fetchMock.mockReset();
    store = new Map<string, string>();
    vi.stubGlobal('fetch', fetchMock);
    vi.stubGlobal('localStorage', {
      getItem: (k: string) => store.get(k) ?? null,
      setItem: (k: string, v: string) => { store.set(k, v); },
      removeItem: (k: string) => { store.delete(k); },
      clear: () => { store.clear(); },
    });
    document.cookie = 'XSRF-TOKEN=t1; path=/';
  });

  afterEach(() => {
    vi.unstubAllGlobals();
  });

  it('preserves queued deliveries on failed sync and surfaces error notice', async () => {
    writeOfflineQueue(base, [
      { idempotencyKey: 'k1', body: { ballNumber: 1, control: 'DOT', runs: 0 }, queuedAt: '2026-12-30T10:00:00Z' },
    ]);
    fetchMock.mockResolvedValue(new Response(JSON.stringify({ code: 'CONFLICT', detail: 'Version changed' }), { status: 409 }));
    const onSynced = vi.fn();

    const { result } = renderHook(() => useOfflineBallSync(base, 5, onSynced));
    await waitFor(() => expect(result.current.syncNotice).toMatch(/Version changed/i));
    expect(readOfflineQueue(base)).toHaveLength(1);
    expect(onSynced).not.toHaveBeenCalled();
  });

  it('flushes queued deliveries and reports synced count when online succeeds', async () => {
    writeOfflineQueue(base, [
      { idempotencyKey: 'k2', body: { ballNumber: 1, control: 'DOT', runs: 0 }, queuedAt: '2026-12-30T10:00:00Z' },
    ]);
    fetchMock.mockResolvedValue(new Response(JSON.stringify({ version: 6, status: 'LIVE' }), { status: 200 }));
    const onSynced = vi.fn();

    const { result } = renderHook(() => useOfflineBallSync(base, 5, onSynced));
    await waitFor(() => expect(result.current.syncNotice).toMatch(/Synced 1 offline ball/i));
    expect(readOfflineQueue(base)).toHaveLength(0);
    expect(onSynced).toHaveBeenCalledWith({ version: 6, status: 'LIVE' });
  });
});

describe('useRulesPreview stale response and retry handling', () => {
  const fetchMock = vi.fn();

  beforeEach(() => {
    fetchMock.mockReset();
    vi.stubGlobal('fetch', fetchMock);
    document.cookie = 'XSRF-TOKEN=t1; path=/';
  });

  afterEach(() => {
    vi.unstubAllGlobals();
  });

  it('surfaces preview failures and succeeds on retry', async () => {
    let calls = 0;
    fetchMock.mockImplementation(async () => {
      calls++;
      if (calls === 1) {
        return new Response(JSON.stringify({ detail: 'Preview unavailable' }), { status: 500 });
      }
      return new Response(JSON.stringify({ violations: [], warnings: [], changes: [], impact: {} }), { status: 200 });
    });

    const draft = makeRules();
    const { result } = renderHook(() => useRulesPreview('t1', draft));
    await waitFor(() => expect(result.current.error).toBeDefined());

    act(() => { result.current.retry(); });
    await waitFor(() => expect(result.current.preview).toBeDefined());
    expect(result.current.error).toBeUndefined();
  });
});

describe('AdminTournamentReadOnly', () => {
  const fetchMock = vi.fn();

  beforeEach(() => {
    fetchMock.mockReset();
    vi.stubGlobal('fetch', fetchMock);
  });

  afterEach(() => {
    vi.unstubAllGlobals();
  });

  it('shows read-only setup rules, filterable teams, error retry, and fallback for restricted sections', async () => {
    fetchMock.mockImplementation(async (url: string) => {
      if (url.endsWith('/rules')) {
        return new Response(JSON.stringify({ rules: { teamCount: 6, freeHit: true, notes: null } }), { status: 200 });
      }
      if (url.endsWith('/teams')) {
        return new Response(JSON.stringify([
          { id: '1', position: 1, name: 'Kings', shortCode: 'KNG' },
          { id: '2', position: 2, name: 'Titans', shortCode: 'TTN' },
        ]), { status: 200 });
      }
      return new Response(JSON.stringify({ detail: 'Server failed' }), { status: 500 });
    });

    const { rerender } = renderWithProviders(
      <AdminTournamentReadOnly tid="t1" section="setup" viewerCode="VC1" />,
    );
    expect(await screen.findByText('Tournament settings')).toBeVisible();
    expect(screen.getByText('Yes')).toBeVisible();
    expect(screen.getByText('—')).toBeVisible();

    rerender(<AdminTournamentReadOnly tid="t1" section="teams" viewerCode="VC1" />);
    expect(await screen.findByText('Kings')).toBeVisible();
    await userEvent.type(screen.getByLabelText('Filter teams'), 'Titans');
    expect(screen.queryByText('Kings')).not.toBeInTheDocument();
    expect(screen.getByText('Titans')).toBeVisible();

    await userEvent.clear(screen.getByLabelText('Filter teams'));
    await userEvent.type(screen.getByLabelText('Filter teams'), 'NoSuchTeam');
    expect(screen.getByText('No matching records.')).toBeVisible();

    rerender(<AdminTournamentReadOnly tid="t1" section="fixtures" viewerCode="VC1" />);
    expect(await screen.findByRole('button', { name: 'Retry' })).toBeVisible();

    rerender(<AdminTournamentReadOnly tid="t1" section="access" viewerCode="VC1" />);
    expect(screen.getByText('Read-only tournament access')).toBeVisible();
    expect(screen.getByRole('link', { name: /View tournament and scorecards/i })).toHaveAttribute('href', '/v/VC1');
  });

  it('renders readable rule groups, auction summary without version, and squad cards', async () => {
    fetchMock.mockImplementation(async (url: string) => {
      if (url.endsWith('/rules')) {
        return new Response(JSON.stringify({
          rules: {
            format: 'LEAGUE',
            roundRobin: 'SINGLE',
            playoffFormat: 'IPL',
            teamCount: 6,
            bowlingPatternType: 'FRESH_EVERY_OVER',
            bowlingPattern: [2, 1],
            lastBatterPlaysAlone: false,
            soloRunCounting: 'PAIRS_ONLY',
            tiePolicy: 'LEAGUE_POINT_KNOCKOUT_SUPER_OVER',
          },
        }), { status: 200 });
      }
      if (url.endsWith('/auction')) {
        return new Response(JSON.stringify({ status: 'IN_PROGRESS', round: 2, version: 19 }), { status: 200 });
      }
      if (url.endsWith('/squads')) {
        return new Response(JSON.stringify([
          { teamName: 'Kings', purseRemaining: 4500, members: [{ name: 'Virat' }, { name: 'Rohit' }] },
        ]), { status: 200 });
      }
      return new Response('{}', { status: 200 });
    });

    const { rerender } = renderWithProviders(
      <AdminTournamentReadOnly tid="t1" section="setup" viewerCode="VC1" />,
    );
    expect(await screen.findByText('Teams and squads')).toBeVisible();
    expect(screen.getByText('Single round-robin')).toBeVisible();
    expect(screen.getByText('Fresh bowler every over')).toBeVisible();
    expect(screen.getByText('League: 1 point each; knockout: Super Over')).toBeVisible();
    // Conditional fields that do not apply are hidden
    expect(screen.queryByText('Playoffs')).not.toBeInTheDocument();
    expect(screen.queryByText('Solo batter runs')).not.toBeInTheDocument();

    rerender(<AdminTournamentReadOnly tid="t1" section="auction" viewerCode="VC1" />);
    expect(await screen.findByText('In progress')).toBeVisible();
    expect(screen.getByText('2')).toBeVisible();
    expect(screen.queryByText('Version')).not.toBeInTheDocument();

    rerender(<AdminTournamentReadOnly tid="t1" section="squads" viewerCode="VC1" />);
    expect(await screen.findByText('Kings')).toBeVisible();
    expect(screen.getByText('Virat')).toBeVisible();
    expect(screen.getByText('Rohit')).toBeVisible();
    expect(screen.getByText('4500')).toBeVisible();
  });
});

import { BallEntryModal } from '../features/scoring/BallEntryModal';

describe('BallEntryModal dismissal and keyboard interactions', () => {
  it('handles wicket dismissal types, free-hit restrictions, run-out batter selection, and retired hurt', async () => {
    const onSubmitBall = vi.fn();
    const onConfirmBall = vi.fn();
    const onClose = vi.fn();
    const setDismissalType = vi.fn();
    const setDismissedWho = vi.fn();
    const setFielder = vi.fn();
    const setRuns = vi.fn();
    const setExtraWicket = vi.fn();
    const setShowCustomRuns = vi.fn();

    const baseProps = {
      pendingControl: 'WICKET',
      busy: false,
      isWicket: true,
      isRetiredHurt: false,
      isQuickRunControl: false,
      freeHitPending: false,
      extraWicket: 'NONE' as const,
      setExtraWicket,
      dismissalType: 'BOWLED',
      setDismissalType,
      dismissedWho: 'striker' as const,
      setDismissedWho,
      fielder: '',
      setFielder,
      runs: '0',
      setRuns,
      showCustomRuns: false,
      setShowCustomRuns,
      effectiveStriker: 'p1',
      effectiveNonStriker: 'p2',
      playerName: (id: string) => (id === 'p1' ? 'Virat' : 'Rohit'),
      fielderSelect: () => <select aria-label="Fielder"><option value="f1">Jadeja</option></select>,
      onSubmitBall,
      onConfirmBall,
      onClose,
    };

    const { rerender } = render(<BallEntryModal {...baseProps} />);
    await userEvent.click(screen.getByRole('button', { name: 'Caught' }));
    expect(setDismissalType).toHaveBeenCalledWith('CAUGHT');
    expect(setFielder).toHaveBeenCalledWith('');
    expect(setDismissedWho).toHaveBeenCalledWith('striker');
    expect(setRuns).toHaveBeenCalledWith('0');

    await userEvent.click(screen.getByRole('button', { name: 'Run out' }));
    expect(setDismissalType).toHaveBeenCalledWith('RUN_OUT');
    expect(setDismissedWho).toHaveBeenCalledWith('');

    rerender(<BallEntryModal {...baseProps} dismissalType="RUN_OUT" dismissedWho="nonStriker" runs="2" />);
    await userEvent.click(screen.getByRole('button', { name: 'Rohit (non-striker)' }));
    expect(setDismissedWho).toHaveBeenCalledWith('nonStriker');
    await userEvent.click(screen.getByRole('button', { name: '3' }));
    expect(setRuns).toHaveBeenCalledWith('3');
    await userEvent.click(screen.getByRole('button', { name: 'Record wicket' }));
    expect(onConfirmBall).toHaveBeenCalledTimes(1);

    rerender(<BallEntryModal {...baseProps} freeHitPending />);
    expect(screen.getByRole('button', { name: 'Caught' })).toBeDisabled();
    expect(screen.getByRole('button', { name: 'Run out' })).toBeEnabled();

    rerender(
      <BallEntryModal
        {...baseProps}
        pendingControl="RETIRED_HURT"
        isWicket={false}
        isRetiredHurt
      />,
    );
    await userEvent.click(screen.getByRole('button', { name: 'Rohit (non-striker)' }));
    expect(onSubmitBall).toHaveBeenCalledWith('RETIRED_HURT', 0, 'RETIRED_HURT', 'nonStriker');
  });
});
