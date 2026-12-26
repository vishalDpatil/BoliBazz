import { act, screen, waitFor } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { App } from './App';
import { renderWithProviders } from './test/testUtils';

describe('App lazy routes coverage', () => {
  const fetchMock = vi.fn();

  beforeEach(() => {
    fetchMock.mockReset();
    fetchMock.mockImplementation(async (url: string) => {
      if (url === '/api/v1/auth/me') {
        return new Response(
          JSON.stringify({ username: 'org', roles: ['ORGANIZER'], mustChangePassword: false }),
          { status: 200 },
        );
      }
      if (url.endsWith('/rules')) {
        return new Response(JSON.stringify({ version: 1, rules: { format: 'LEAGUE' } }), { status: 200 });
      }
      if (url.includes('/viewer/') && url.endsWith('/overview')) {
        return new Response(JSON.stringify({ tournamentName: 'Cup', status: 'DRAFT', liveMatches: [], recentResults: [], upcomingMatches: [] }), { status: 200 });
      }
      if (url.includes('/leaderboards')) {
        return new Response(JSON.stringify({ batting: [], bowling: [], fielding: [] }), { status: 200 });
      }
      if (url.includes('/auction')) {
        return new Response(JSON.stringify({ status: 'NOT_STARTED', currentLot: null, teams: [], sets: [], recentSales: [] }), { status: 200 });
      }
      if (url.includes('/viewer/')) {
        return new Response(JSON.stringify([]), { status: 200 });
      }
      return new Response(JSON.stringify([]), { status: 200 });
    });
    vi.stubGlobal('fetch', fetchMock);
  });

  afterEach(() => {
    vi.unstubAllGlobals();
    vi.restoreAllMocks();
  });

  it('loads all public, registration, organizer, and scorer lazy route chunks', async () => {
    const routes = [
      '/login',
      '/forgot-password',
      '/set-password',
      '/change-password',
      '/v',
      '/preview/champions-wall',
      '/v/CODE1/big-screen',
      '/v/CODE1',
      '/v/CODE1/auction',
      '/v/CODE1/squads',
      '/v/CODE1/fixtures',
      '/v/CODE1/standings',
      '/v/CODE1/leaderboards',
      '/v/CODE1/exports',
      '/v/CODE1/matches/m1',
      '/r/tok1',
      '/',
      '/templates',
      '/t/t1/setup',
      '/t/t1/teams',
      '/t/t1/applicants',
      '/t/t1/access',
      '/t/t1/auction',
      '/t/t1/auction-history',
      '/t/t1/squads',
      '/t/t1/fixtures',
      '/t/t1/fixtures/m1/lineup/tm1',
      '/t/t1/matches/m1/scoring',
      '/t/t1/matches/m1/corrections',
      '/t/t1/standings',
      '/t/t1/leaderboards',
      '/t/t1/exports',
    ];

    for (const route of routes) {
      const view = renderWithProviders(<App />, { route });
      await act(async () => {
        await vi.dynamicImportSettled();
      });
      view.unmount();
    }

    // Also test unknown route fallback
    renderWithProviders(<App />, { route: '/no-such-route' });
    await waitFor(() => {
      expect(screen.getByText('Page not found')).toBeInTheDocument();
    });
  });
});
