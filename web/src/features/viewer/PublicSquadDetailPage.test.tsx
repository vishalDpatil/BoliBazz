import { cleanup, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { Route, Routes } from 'react-router-dom';
import { afterEach, expect, it, vi } from 'vitest';
import { renderWithProviders } from '../../test/testUtils';
import { PublicSquadDetailPage } from './PublicSquadDetailPage';

afterEach(() => {
  cleanup();
  vi.unstubAllGlobals();
});

it('opens a player profile from its active roster with personal statistics', async () => {
  vi.stubGlobal('fetch', vi.fn().mockImplementation((url: string) => {
    if (String(url).includes('/leaderboards')) {
      return Promise.resolve(Response.json({
        mostRuns: [{
          rank: 1,
          squadMemberId: 'arjun',
          playerName: 'Arjun',
          teamName: 'Kings',
          matches: 2,
          runs: 48,
          ballsFaced: 30,
          ones: 12,
          twos: 6,
          strikeRate: 160.0,
          matchLines: [{ matchId: 'm1', matchLabel: 'KIN v ROY', runs: 30, ballsFaced: 18, wickets: 1, legalBalls: 12, runsConceded: 10, mvpPoints: 42 }],
        }],
        mostWickets: [{
          rank: 2,
          squadMemberId: 'arjun',
          playerName: 'Arjun',
          teamName: 'Kings',
          matches: 2,
          wickets: 3,
          legalBalls: 13,
          runsConceded: 18,
          dots: 5,
          wides: 1,
          noBalls: 0,
          economy: 8.31,
          matchLines: [],
        }],
        mvp: [{
          rank: 1,
          squadMemberId: 'arjun',
          playerName: 'Arjun',
          teamName: 'Kings',
          matches: 2,
          mvpPoints: 89,
          runs: 48,
          wickets: 3,
          dots: 5,
          matchLines: [],
        }],
        fielding: [{
          playerName: 'Arjun',
          teamName: 'Kings',
          catches: 2,
          stumpings: 0,
          caughtAndBowled: 1,
          dismissals: 3,
        }],
      }));
    }
    return Promise.resolve(Response.json([{
      teamName: 'Kings',
      members: [
        { name: 'Arjun', status: 'ACTIVE', role: 'BATSMAN', price: 100, acquiredVia: 'CAPTAIN', shareCardPath: '/exports/arjun.png' },
        { name: 'Dev', status: 'WITHDRAWN', role: 'BOWLER', shareCardPath: '/exports/dev.png' },
      ],
    }]));
  }));
  renderWithProviders(
    <Routes>
      <Route path="/v/:code/squads/:teamName" element={<PublicSquadDetailPage />} />
      <Route path="/v/:code/squads/:teamName/players/:memberCard" element={<PublicSquadDetailPage />} />
    </Routes>, { route: '/v/CUP/squads/Kings' },
  );
  expect(await screen.findByRole('heading', { name: 'Active roster' })).toBeVisible();
  expect(screen.queryByText('Dev')).toBeNull();
  await userEvent.click(screen.getByRole('link', { name: 'Arjun' }));
  expect(await screen.findByRole('heading', { name: 'Arjun' })).toBeVisible();
  expect(screen.getByRole('link', { name: 'Download player card' })).toHaveAttribute('href', '/exports/arjun.png');
  expect(await screen.findByText(/Batting · #1/)).toBeVisible();
  expect(screen.getByText(/Bowling · #2/)).toBeVisible();
  expect(screen.getByText(/Fielding/)).toBeVisible();
  expect(screen.getByText(/MVP · #1/)).toBeVisible();
  expect(screen.getByText('KIN v ROY')).toBeVisible();
});

it('shows an empty statistics message when no official stats exist', async () => {
  vi.stubGlobal('fetch', vi.fn().mockImplementation((url: string) => {
    if (String(url).includes('/leaderboards')) {
      return Promise.resolve(Response.json({ mostRuns: [], mostWickets: [], mvp: [], fielding: [] }));
    }
    return Promise.resolve(Response.json([{
      teamName: 'Kings',
      members: [
        { name: 'Arjun', status: 'ACTIVE', role: 'BATSMAN', price: 100, acquiredVia: 'CAPTAIN', shareCardPath: '/exports/arjun.png' },
      ],
    }]));
  }));
  renderWithProviders(
    <Routes>
      <Route path="/v/:code/squads/:teamName/players/:memberCard" element={<PublicSquadDetailPage />} />
    </Routes>, { route: '/v/CUP/squads/Kings/players/arjun.png' },
  );
  expect(await screen.findByText('No official match statistics yet.')).toBeVisible();
});

it('handles unavailable squads, missing players, query errors, and name-based stat fallback', async () => {
  vi.stubGlobal('fetch', vi.fn().mockResolvedValueOnce(new Response('fail', { status: 500 })));
  renderWithProviders(
    <Routes>
      <Route path="/v/:code/squads/:teamName" element={<PublicSquadDetailPage />} />
    </Routes>, { route: '/v/CUP/squads/Kings' },
  );
  expect(await screen.findByText('Something went wrong. Please try again.')).toBeVisible();
  cleanup();

  vi.stubGlobal('fetch', vi.fn().mockImplementation((url: string) => {
    if (String(url).includes('/leaderboards')) {
      return Promise.resolve(new Response('boom', { status: 500 }));
    }
    return Promise.resolve(Response.json([{
      teamName: 'Kings',
      members: [
        { name: 'Arjun', status: 'ACTIVE', role: 'CUSTOM_ROLE', price: 50, acquiredVia: 'BID', shareCardPath: null },
        { name: 'Vikram', status: 'ACTIVE', role: 'BOWLER', price: 60, acquiredVia: 'BID', shareCardPath: '/exports/vikram.png' },
      ],
    }]));
  }));
  renderWithProviders(
    <Routes>
      <Route path="/v/:code/squads/:teamName" element={<PublicSquadDetailPage />} />
    </Routes>, { route: '/v/CUP/squads/Kings' },
  );
  expect(await screen.findByText('Arjun')).toBeVisible();
  expect(screen.getByText('CUSTOM_ROLE')).toBeVisible();
  cleanup();

  renderWithProviders(
    <Routes>
      <Route path="/v/:code/squads/:teamName" element={<PublicSquadDetailPage />} />
    </Routes>, { route: '/v/CUP/squads/Unknown' },
  );
  expect(await screen.findByRole('heading', { name: 'Squad unavailable' })).toBeVisible();
  cleanup();

  renderWithProviders(
    <Routes>
      <Route path="/v/:code/squads/:teamName/players/:memberCard" element={<PublicSquadDetailPage />} />
    </Routes>, { route: '/v/CUP/squads/Kings/players/missing.png' },
  );
  expect(await screen.findByRole('heading', { name: 'Player unavailable' })).toBeVisible();
  cleanup();

  vi.stubGlobal('fetch', vi.fn().mockImplementation((url: string) => {
    if (String(url).includes('/leaderboards')) {
      return Promise.resolve(new Response('boom', { status: 500 }));
    }
    return Promise.resolve(Response.json([{
      teamName: 'Kings',
      members: [
        { name: 'Vikram', status: 'ACTIVE', role: 'CUSTOM_ROLE', price: 60, acquiredVia: 'BID', shareCardPath: '/exports/vikram.png' },
      ],
    }]));
  }));
  renderWithProviders(
    <Routes>
      <Route path="/v/:code/squads/:teamName/players/:memberCard" element={<PublicSquadDetailPage />} />
    </Routes>, { route: '/v/CUP/squads/Kings/players/vikram.png' },
  );
  expect(await screen.findByText('Official statistics are unavailable right now.')).toBeVisible();
  cleanup();

  vi.stubGlobal('fetch', vi.fn().mockImplementation((url: string) => {
    if (String(url).includes('/leaderboards')) {
      return Promise.resolve(Response.json({
        mostRuns: [],
        mostWickets: [{
          rank: 1,
          squadMemberId: 'other-id',
          playerName: 'Vikram',
          teamName: 'Kings',
          matches: 1,
          wickets: 2,
          legalBalls: 12,
          runsConceded: 8,
          dots: 4,
          wides: 0,
          noBalls: 0,
          economy: 4.0,
          matchLines: [{ matchLabel: 'KIN v TIT', runs: 5, ballsFaced: 4, wickets: 2, legalBalls: 12, runsConceded: 8, mvpPoints: 33 }],
        }],
        mvp: [{
          rank: 1,
          squadMemberId: 'other-id',
          playerName: 'Vikram',
          teamName: 'Kings',
          matches: 1,
          mvpPoints: 33,
          runs: 5,
          wickets: 2,
          dots: 4,
          matchLines: [],
        }],
        fielding: [],
      }));
    }
    return Promise.resolve(Response.json([{
      teamName: 'Kings',
      members: [
        { name: 'Vikram', status: 'ACTIVE', role: 'BOWLER', price: 60, acquiredVia: 'BID', shareCardPath: '/exports/vikram.png' },
      ],
    }]));
  }));
  renderWithProviders(
    <Routes>
      <Route path="/v/:code/squads/:teamName/players/:memberCard" element={<PublicSquadDetailPage />} />
    </Routes>, { route: '/v/CUP/squads/Kings/players/vikram.png' },
  );
  expect(await screen.findByText('KIN v TIT')).toBeVisible();
});
