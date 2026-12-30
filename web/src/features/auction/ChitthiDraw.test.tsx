import { fireEvent, render, screen } from '@testing-library/react';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { expect, it, vi } from 'vitest';
import { api, type SquadView } from '../../api';
import { downloadDrawPoster } from './drawPoster';
import { ChitthiDraw } from './ChitthiDraw';

vi.mock('../../api', () => ({ api: vi.fn(), newKey: () => 'unique' }));
vi.mock('./drawPoster', () => ({ downloadDrawPoster: vi.fn() }));

it('AC_DRAW_02 reloads a stale manual selection and keeps confirmed assignments on close', async () => {
  const teams = [{ teamId: 'a', teamName: 'Kings', members: [] }] as unknown as SquadView[];
  const players = [{ id: '1', name: 'Dev', approvedRole: 'BOWLER' }];
  const draw = { manual: true, owners: ['Sam'], teams: ['a'], captains: ['1'], saved: [] };
  vi.mocked(api).mockReset().mockResolvedValueOnce({ ...draw, version: 1, stage: 'OWNER' })
    .mockRejectedValueOnce(new Error('Review the latest step.'))
    .mockResolvedValueOnce({ ...draw, version: 2, stage: 'TEAM', current: { owner: 'Sam' } })
    .mockResolvedValueOnce({ ...draw, version: 3, stage: 'CAPTAIN', current: { owner: 'Sam', team: 'a' } })
    .mockResolvedValueOnce({ ...draw, version: 4, stage: 'REVEAL', current: { owner: 'Sam', team: 'a', captain: '1' } })
    .mockResolvedValueOnce({ version: 5, stage: 'SETUP', saved: [{ owner: 'Jay' }] });
  const confirm = vi.spyOn(window, 'confirm').mockReturnValueOnce(false).mockReturnValueOnce(true);
  render(<QueryClientProvider client={new QueryClient()}>
    <ChitthiDraw tid="t" teams={teams} players={players} />
  </QueryClientProvider>);
  fireEvent.click(screen.getByText(/Chitthi draw/));
  fireEvent.click(await screen.findByRole('button', { name: 'Sam' }));
  expect(await screen.findByRole('alert')).toHaveTextContent('Review the latest step.');
  fireEvent.click(await screen.findByRole('button', { name: 'Kings' }));
  fireEvent.click(await screen.findByRole('button', { name: 'Dev' }));
  expect(await screen.findByText('Team reveal')).toBeVisible();
  fireEvent.click(screen.getByText('Skip animations'));
  expect(screen.getByText('Skip animations')).toHaveAttribute('aria-pressed', 'true');
  fireEvent.click(screen.getByText('Close draw'));
  expect(screen.getByText('Team reveal')).toBeVisible();
  fireEvent.click(screen.getByText('Close draw'));
  expect(await screen.findByText(/Already assigned owners/)).toHaveTextContent('Jay');
  confirm.mockRestore();
  vi.mocked(api).mockReset();
});

it('AC_DRAW_01 requires unique owners and confirms the reveal before assignment', async () => {
  const teams = [{ teamId: 'a', teamName: 'Kings', members: [] }] as unknown as SquadView[];
  const players = [{ id: '1', name: 'Sam', approvedRole: 'BOWLER' }];
  const pick = { team: 'a', captain: '1', owner: 'Sam' };
  vi.mocked(api).mockResolvedValueOnce({ version: 0, stage: 'SETUP' })
    .mockResolvedValueOnce({ version: 1, stage: 'REVEAL', current: pick, saved: [] })
    .mockResolvedValueOnce({ version: 2, stage: 'COMPLETE', saved: [pick] });
  render(<QueryClientProvider client={new QueryClient()}>
    <ChitthiDraw tid="t" teams={teams} players={players} />
  </QueryClientProvider>);
  fireEvent.click(screen.getByText(/Chitthi draw/));
  const lock = await screen.findByText('Lock participants and start');
  fireEvent.click(screen.getByRole('checkbox'));
  fireEvent.change(screen.getByLabelText(/Owner names/), { target: { value: 'Sam\nSam' } });
  expect(lock).toBeDisabled();
  fireEvent.change(screen.getByLabelText(/Owner names/), { target: { value: 'Sam' } });
  fireEvent.click(lock);
  const save = await screen.findByText('Save allocation');
  expect(api).toHaveBeenCalledTimes(2);
  fireEvent.click(save);
  expect(await screen.findByRole('listitem')).toHaveTextContent('Sam → Kings · Sam');
  expect(api).toHaveBeenLastCalledWith('/api/v1/tournaments/t/captain-draw',
    expect.objectContaining({ headers: { 'If-Match': '1', 'Idempotency-Key': 'unique' } }));
  fireEvent.click(screen.getByRole('button', { name: 'Download poster' }));
  expect(downloadDrawPoster).toHaveBeenCalledWith('Chitthi Draw Reveal', [
    { owner: 'Sam', teamName: 'Kings', captainName: 'Sam' },
  ]);
});

it('covers query reload, digital draw, owner invitation, fullscreen toggle, and fallbacks', async () => {
  const teams = [{ teamId: 'a', teamName: 'Kings', members: [] }] as unknown as SquadView[];
  const players = [{ id: '1', name: 'Dev', approvedRole: 'BOWLER' }];
  const originalFsEnabled = document.fullscreenEnabled;
  const originalFsEl = document.fullscreenElement;
  Object.defineProperty(document, 'fullscreenEnabled', { configurable: true, value: true });
  Object.defineProperty(document, 'fullscreenElement', { configurable: true, value: null });
  const exitFullscreen = vi.fn().mockResolvedValue(undefined);
  Object.defineProperty(document, 'exitFullscreen', { configurable: true, value: exitFullscreen });
  const reqFs = vi.fn().mockResolvedValue(undefined);

  vi.mocked(api).mockReset()
    .mockRejectedValueOnce(new Error('Network down'))
    .mockResolvedValueOnce({ version: 0, stage: 'SETUP', manual: false, owners: [], teams: [], captains: [], saved: [] })
    .mockResolvedValueOnce({
      version: 1,
      stage: 'OWNER',
      manual: false,
      owners: ['Sam'],
      teams: ['a'],
      captains: ['1'],
      current: null,
      saved: [],
    })
    .mockResolvedValueOnce({
      version: 2,
      stage: 'TEAM',
      manual: false,
      owners: [],
      teams: ['a'],
      captains: ['1'],
      current: { owner: 'Sam', team: null, captain: null },
      saved: [],
    })
    .mockRejectedValueOnce('bad-invite')
    .mockResolvedValueOnce({ token: 'tok-123' })
    .mockRejectedValueOnce('non-error-draw-fail')
    .mockResolvedValueOnce({
      version: 3,
      stage: 'CAPTAIN',
      manual: false,
      owners: [],
      teams: [],
      captains: ['missing'],
      current: { owner: 'Sam', team: 'missing-team', captain: 'missing-player' },
      saved: [{ owner: 'Old', team: 'missing-team', captain: 'missing-player' }],
    });

  render(<QueryClientProvider client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}>
    <ChitthiDraw tid="t" teams={teams} players={players} />
  </QueryClientProvider>);

  fireEvent.click(screen.getByText(/Chitthi draw/));
  fireEvent.click(await screen.findByRole('button', { name: 'Reload draw' }));

  const modeSelect = await screen.findByLabelText(/Draw mode/);
  fireEvent.change(modeSelect, { target: { value: 'manual' } });
  fireEvent.change(modeSelect, { target: { value: 'digital' } });

  const checkbox = screen.getByRole('checkbox');
  fireEvent.click(checkbox);
  fireEvent.click(checkbox);
  fireEvent.click(checkbox);
  fireEvent.change(screen.getByLabelText(/Owner names/), { target: { value: 'Sam' } });
  fireEvent.click(screen.getByRole('button', { name: 'Lock participants and start' }));

  expect(await screen.findByRole('button', { name: 'Draw owner' })).toBeVisible();
  const stageDiv = screen.getByRole('button', { name: 'Toggle full screen' }).closest('.chitthi') as HTMLDivElement;
  stageDiv.requestFullscreen = reqFs;
  fireEvent.click(screen.getByRole('button', { name: 'Toggle full screen' }));
  expect(reqFs).toHaveBeenCalledTimes(1);
  Object.defineProperty(document, 'fullscreenElement', { configurable: true, value: stageDiv });
  fireEvent.click(screen.getByRole('button', { name: 'Toggle full screen' }));
  expect(exitFullscreen).toHaveBeenCalledTimes(1);

  fireEvent.click(screen.getByRole('button', { name: 'Draw owner' }));
  const inviteBtn = await screen.findByRole('button', { name: 'Invite Sam to draw' });
  fireEvent.click(inviteBtn);
  expect(await screen.findByRole('alert')).toHaveTextContent('Could not create the invitation.');

  fireEvent.click(inviteBtn);
  const linkInput = await screen.findByLabelText('Owner invitation link') as HTMLInputElement;
  const selectSpy = vi.spyOn(linkInput, 'select');
  fireEvent.focus(linkInput);
  expect(selectSpy).toHaveBeenCalled();

  fireEvent.click(screen.getByRole('button', { name: 'Draw team' }));
  expect(await screen.findByRole('alert')).toHaveTextContent('Check the latest draw before retrying.');
  expect((await screen.findAllByText('Player unavailable')).length).toBeGreaterThan(0);
  expect(screen.getAllByText('Team unavailable').length).toBeGreaterThan(0);

  Object.defineProperty(document, 'fullscreenEnabled', { configurable: true, value: originalFsEnabled });
  Object.defineProperty(document, 'fullscreenElement', { configurable: true, value: originalFsEl });
});
