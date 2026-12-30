import { cleanup } from '@testing-library/react';
import { afterEach, beforeEach, describe, it, vi } from 'vitest';
import { App } from './App';
import { renderWithProviders } from './test/testUtils';

describe('App lazy route loaders', () => {
  const fetchMock = vi.fn();

  beforeEach(() => {
    fetchMock.mockReset();
    vi.stubGlobal('fetch', fetchMock);
    fetchMock.mockImplementation(async (url: string) => {
      if (url === '/api/v1/auth/me') {
        return new Response(JSON.stringify({ username: 'org1', roles: ['ORGANIZER'], mustChangePassword: false }), { status: 200 });
      }
      return new Response(JSON.stringify({}), { status: 200 });
    });
  });

  afterEach(() => {
    vi.unstubAllGlobals();
    vi.restoreAllMocks();
  });

  it('resolves all lazy route chunks without crashing', async () => {
    const routes = [
      '/forgot-password',
      '/set-password',
      '/change-password',
      '/templates',
      '/r/tok',
      '/v/CODE',
      '/v/CODE/auction',
      '/v/CODE/squads',
      '/v/CODE/fixtures',
      '/v/CODE/standings',
      '/v/CODE/leaderboards',
      '/v/CODE/exports',
      '/v/CODE/matches/m1',
      '/v/CODE/big-screen',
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
      renderWithProviders(<App />, { route });
      await vi.dynamicImportSettled();
      cleanup();
    }

    fetchMock.mockImplementation(async (url: string) => {
      if (url === '/api/v1/auth/me') {
        return new Response(JSON.stringify({ username: 'sc1', roles: ['SCORER'], mustChangePassword: false }), { status: 200 });
      }
      return new Response(JSON.stringify({}), { status: 200 });
    });
    for (const route of ['/scorer', '/scorer/fixtures/m1/lineup/tm1', '/scorer/matches/m1/scoring']) {
      renderWithProviders(<App />, { route });
      await vi.dynamicImportSettled();
      cleanup();
    }

    fetchMock.mockImplementation(async (url: string) => {
      if (url === '/api/v1/auth/me') {
        return new Response(JSON.stringify({ username: 'ad1', roles: ['PLATFORM_ADMIN'], mustChangePassword: false }), { status: 200 });
      }
      return new Response(JSON.stringify({}), { status: 200 });
    });
    renderWithProviders(<App />, { route: '/admin' });
    await vi.dynamicImportSettled();
  });
});
