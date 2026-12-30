import { cleanup, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { Route, Routes } from 'react-router-dom';
import { afterEach, expect, it, vi } from 'vitest';
import { renderWithProviders } from '../../test/testUtils';
import { PublicAwardsPage } from './PublicAwardsPage';

afterEach(() => {
  cleanup();
  vi.unstubAllGlobals();
});

it('shows the champion and official tournament leaders when the final is complete', async () => {
  vi.stubGlobal('fetch', vi.fn().mockImplementation((url: string) => {
    if (String(url).includes('/fixtures')) {
      return Promise.resolve(Response.json({
        matches: [{
          id: 'f1',
          slotLabel: 'Final',
          stage: 'FINAL',
          status: 'OFFICIAL',
          homeTeam: 'Kings',
          awayTeam: 'Royals',
          winnerTeam: 'Kings',
          resultSummary: 'Kings won by 5 runs',
        }],
      }));
    }
    return Promise.resolve(Response.json({
      mostRuns: [{ playerName: 'Virat', teamName: 'Kings', runs: 124 }],
      mostWickets: [{ playerName: 'Bumrah', teamName: 'Kings', wickets: 9 }],
      mvp: [{ playerName: 'Hardik', teamName: 'Kings', mvpPoints: 185 }],
      fielding: [],
    }));
  }));

  renderWithProviders(
    <Routes><Route path="/v/:code/awards" element={<PublicAwardsPage />} /></Routes>,
    { route: '/v/CUP/awards' },
  );

  expect(await screen.findByRole('heading', { name: 'Champion and awards' })).toBeVisible();
  expect(await screen.findByText('Virat')).toBeVisible();
  expect(screen.getByText(/124 runs/)).toBeVisible();
  expect(screen.getByText('Bumrah')).toBeVisible();
  expect(screen.getByText(/9 wkts/)).toBeVisible();
  expect(screen.getByText('Hardik')).toBeVisible();
  expect(screen.getByText(/185 pts/)).toBeVisible();
  expect(screen.getByText('No recorded leader')).toBeVisible();
  expect(screen.getByRole('link', { name: 'Full leaderboards' })).toHaveAttribute('href', '/v/CUP/leaderboards');
});

it('handles pending final and fixtures error retry', async () => {
  let failFixtures = true;
  vi.stubGlobal('fetch', vi.fn().mockImplementation((url: string) => {
    if (String(url).includes('/fixtures')) {
      if (failFixtures) {
        return Promise.resolve(new Response(JSON.stringify({ detail: 'Boom' }), { status: 500, headers: { 'Content-Type': 'application/json' } }));
      }
      return Promise.resolve(Response.json({ matches: [] }));
    }
    return Promise.resolve(new Response(JSON.stringify({ detail: 'Boom' }), { status: 500, headers: { 'Content-Type': 'application/json' } }));
  }));

  renderWithProviders(
    <Routes><Route path="/v/:code/awards" element={<PublicAwardsPage />} /></Routes>,
    { route: '/v/CUP/awards' },
  );

  expect(await screen.findByText(/Could not load the final result/)).toBeVisible();
  failFixtures = false;
  await userEvent.click(screen.getByRole('button', { name: 'Retry' }));
  expect(await screen.findByText('The final result is pending.')).toBeVisible();
});

it('shows an error state when leaders fail to load after a final and retries', async () => {
  let failBoards = true;
  vi.stubGlobal('fetch', vi.fn().mockImplementation((url: string) => {
    if (String(url).includes('/fixtures')) {
      return Promise.resolve(Response.json({
        matches: [{ id: 'f1', slotLabel: 'Final', stage: 'FINAL', status: 'OFFICIAL', homeTeam: 'Kings', awayTeam: 'Royals', winnerTeam: 'Kings' }],
      }));
    }
    if (failBoards) {
      return Promise.resolve(new Response(JSON.stringify({ detail: 'Boom' }), { status: 500, headers: { 'Content-Type': 'application/json' } }));
    }
    return Promise.resolve(Response.json({ mostRuns: [], mostWickets: [], mvp: [], fielding: [] }));
  }));

  renderWithProviders(
    <Routes><Route path="/v/:code/awards" element={<PublicAwardsPage />} /></Routes>,
    { route: '/v/CUP/awards' },
  );

  expect(await screen.findByText(/Could not load tournament leaders/)).toBeVisible();
  failBoards = false;
  await userEvent.click(screen.getByRole('button', { name: 'Retry' }));
  expect(await screen.findAllByText('No recorded leader')).toHaveLength(4);
});
