import { cleanup, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { Route, Routes } from 'react-router-dom';
import { afterEach, expect, it, vi } from 'vitest';
import { renderWithProviders } from '../../test/testUtils';
import { BigScreenPage } from './BigScreenPage';

afterEach(() => {
  cleanup();
  vi.unstubAllGlobals();
  vi.restoreAllMocks();
});

it('shows the public live draw reveal and triggers poster export before the auction starts', async () => {
  const ctx = { fillStyle: '', font: '', textAlign: '', fillRect: vi.fn(), fillText: vi.fn() };
  vi.spyOn(HTMLCanvasElement.prototype, 'getContext').mockReturnValue(ctx as unknown as CanvasRenderingContext2D);
  vi.spyOn(HTMLCanvasElement.prototype, 'toDataURL').mockReturnValue('data:image/png;base64,abc');
  const clickSpy = vi.spyOn(HTMLAnchorElement.prototype, 'click').mockImplementation(() => {});

  vi.stubGlobal('fetch', vi.fn().mockImplementation((url: string) => {
    if (String(url).includes('/captain-draw')) {
      return Promise.resolve(Response.json({
        version: 4,
        stage: 'REVEAL',
        manual: false,
        remainingOwners: 1,
        remainingTeams: 1,
        remainingCaptains: 1,
        current: {
          owner: 'Arjun',
          teamName: 'Kings',
          shortCode: 'KIN',
          logoUrl: null,
          captainName: 'Rohit',
          captainPhotoUrl: null,
        },
        saved: [{
          owner: 'Priya',
          teamName: 'Royals',
          shortCode: 'ROY',
          logoUrl: null,
          captainName: 'Smriti',
          captainPhotoUrl: null,
        }],
      }));
    }
    return Promise.resolve(Response.json({
      status: 'NOT_STARTED',
      round: 1,
      setProgress: null,
      lot: null,
      lastBids: [],
      teams: [],
      events: [],
      latestSeq: 0,
    }));
  }));

  renderWithProviders(
    <Routes>
      <Route path="/v/:code/big-screen" element={<BigScreenPage />} />
    </Routes>,
    { route: '/v/CUP/big-screen' },
  );

  expect(await screen.findByRole('heading', { name: 'Team Reveal' })).toBeVisible();
  expect(screen.getByText('Rohit')).toBeVisible();
  expect(screen.getByText('Royals')).toBeVisible();
  await userEvent.click(screen.getByRole('button', { name: 'Download poster' }));
  expect(clickSpy).toHaveBeenCalledTimes(1);
});

it('handles fullscreen toggle, keyboard shortcut, wake lock, and standby draw states', async () => {
  const release = vi.fn().mockResolvedValue(undefined);
  Object.defineProperty(navigator, 'wakeLock', {
    configurable: true,
    value: { request: vi.fn().mockResolvedValue({ release }) },
  });
  const reqFs = vi.fn().mockResolvedValue(undefined);
  const exitFs = vi.fn().mockResolvedValue(undefined);
  Object.defineProperty(document.documentElement, 'requestFullscreen', { configurable: true, value: reqFs });
  Object.defineProperty(document, 'exitFullscreen', { configurable: true, value: exitFs });
  Object.defineProperty(document, 'fullscreenElement', { configurable: true, value: null });

  vi.stubGlobal('fetch', vi.fn().mockImplementation((url: string) => {
    if (String(url).includes('/captain-draw')) {
      return Promise.resolve(Response.json({
        version: 1,
        stage: 'SETUP',
        manual: false,
        remainingOwners: 0,
        remainingTeams: 0,
        remainingCaptains: 0,
        current: null,
        saved: [],
      }));
    }
    return Promise.resolve(Response.json({
      status: 'NOT_STARTED',
      round: 1,
      setProgress: null,
      lot: null,
      lastBids: [],
      teams: [],
      events: [],
      latestSeq: 0,
    }));
  }));

  const view = renderWithProviders(
    <Routes>
      <Route path="/v/:code/big-screen" element={<BigScreenPage />} />
    </Routes>,
    { route: '/v/CUP/big-screen' },
  );

  expect(await screen.findByRole('heading', { name: 'Auction has not started' })).toBeVisible();
  await userEvent.click(screen.getByRole('button', { name: 'Enter fullscreen' }));
  expect(reqFs).toHaveBeenCalledTimes(1);
  Object.defineProperty(document, 'fullscreenElement', { configurable: true, value: document.documentElement });
  document.dispatchEvent(new Event('fullscreenchange'));
  expect(await screen.findByRole('button', { name: 'Exit fullscreen' })).toBeVisible();
  await userEvent.keyboard('f');
  expect(exitFs).toHaveBeenCalledTimes(1);
  Object.defineProperty(document, 'fullscreenElement', { configurable: true, value: null });
  view.unmount();
  expect(release).toHaveBeenCalled();
});

it('shows draw complete with team/captain photos and live auction lot with bids', async () => {
  vi.stubGlobal('fetch', vi.fn().mockImplementation((url: string) => {
    if (String(url).includes('/captain-draw')) {
      return Promise.resolve(Response.json({
        version: 5,
        stage: 'COMPLETE',
        manual: true,
        remainingOwners: 0,
        remainingTeams: 0,
        remainingCaptains: 0,
        current: {
          owner: 'Sam',
          teamName: 'Titans',
          shortCode: null,
          logoUrl: '/api/v1/logo.png',
          captainName: 'Virat',
          captainPhotoUrl: '/api/v1/photo.png',
        },
        saved: [],
      }));
    }
    return Promise.resolve(Response.json({
      status: 'NOT_STARTED',
      round: 1,
      setProgress: null,
      lot: null,
      lastBids: [],
      teams: [],
      events: [],
      latestSeq: 0,
    }));
  }));

  renderWithProviders(
    <Routes>
      <Route path="/v/:code/big-screen" element={<BigScreenPage />} />
    </Routes>,
    { route: '/v/CUP/big-screen' },
  );
  expect(await screen.findByRole('heading', { name: 'Team & Captain Allocation' })).toBeVisible();
  expect(screen.getByText('Draw Complete')).toBeVisible();
  cleanup();

  vi.stubGlobal('fetch', vi.fn().mockResolvedValue(Response.json({
    status: 'LIVE',
    round: 1,
    setProgress: { role: 'BATSMAN', total: 4, left: 2 },
    lot: {
      name: 'Rohit',
      role: 'CUSTOM',
      priceGroup: 'Marquee',
      openingPrice: 100,
      photoUrl: '/api/v1/rohit.png',
      highestBid: { teamName: 'Kings', amount: 250 },
    },
    lastBids: [{ teamName: 'Kings', amount: 250 }, { teamName: 'Royals', amount: 200 }],
    teams: [{
      name: 'Kings',
      logoUrl: '/api/v1/kings.png',
      pointsLeft: 750,
      filled: 2,
      squadSize: 8,
      roleCounts: { BATSMAN: 1, BOWLER: 1 },
      roleLimits: { BATSMAN: { min: 1, max: 4 }, BOWLER: { min: 1, max: 4 } },
    }],
    events: [{ seq: 1, type: 'SOLD', payload: { playerName: 'Dev', teamName: 'Kings', amount: 150 } }],
    latestSeq: 1,
  })));

  renderWithProviders(
    <Routes>
      <Route path="/v/:code/big-screen" element={<BigScreenPage />} />
    </Routes>,
    { route: '/v/CUP/big-screen' },
  );
  expect(await screen.findByText('Rohit')).toBeVisible();
  expect(screen.getByText('Current Highest Bid')).toBeVisible();
  expect(screen.getByText('Leading')).toBeVisible();
  expect(screen.getByText(/Last bids: Kings 250/)).toBeVisible();
});
