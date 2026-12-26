import { screen } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { App } from './App';
import { renderWithProviders } from './test/testUtils';

let throwOnTournaments = false;

vi.mock('./features/auth/LoginPage', () => ({ LoginPage: () => <div>Login Page</div> }));
vi.mock('./features/auth/ForgotPasswordPage', () => ({ ForgotPasswordPage: () => <div>Forgot Page</div> }));
vi.mock('./features/auth/SetPasswordPage', () => ({ SetPasswordPage: () => <div>SetPw Page</div> }));
vi.mock('./features/auth/ChangePasswordPage', () => ({ ChangePasswordPage: () => <div>ChangePw Page</div> }));
vi.mock('./features/tournaments/TournamentsPage', () => ({
  TournamentsPage: () => {
    if (throwOnTournaments) throw new Error('boom');
    return <div>Tournaments Page</div>;
  },
}));
vi.mock('./features/admin/AdminPage', () => ({ AdminPage: () => <div>Admin Page</div> }));
vi.mock('./features/scoring/ScorerHomePage', () => ({ ScorerHomePage: () => <div>Scorer Page</div> }));
vi.mock('./features/viewer/ViewerEntryPage', () => ({ ViewerEntryPage: () => <div>Viewer Entry</div> }));

describe('App routing and role guards', () => {
  const fetchMock = vi.fn();

  beforeEach(() => {
    throwOnTournaments = false;
    fetchMock.mockReset();
    vi.stubGlobal('fetch', fetchMock);
  });

  afterEach(() => {
    vi.unstubAllGlobals();
    vi.restoreAllMocks();
  });

  it('redirects unauthenticated users to /login', async () => {
    fetchMock.mockResolvedValueOnce(new Response(JSON.stringify({ detail: 'Nope' }), { status: 401 }));
    renderWithProviders(<App />, { route: '/' });
    expect(await screen.findByText('Login Page')).toBeInTheDocument();
  });

  it('renders AuthErrorFallback when /api/v1/auth/me fails with network/500 error', async () => {
    fetchMock.mockRejectedValueOnce(new Error('network down'));
    renderWithProviders(<App />, { route: '/' });
    expect(await screen.findByRole('alert')).toHaveTextContent('Could not reach the server');
    fetchMock.mockResolvedValueOnce(
      new Response(JSON.stringify({ username: 'o1', roles: ['ORGANIZER'], mustChangePassword: false }), { status: 200 }),
    );
    await (await import('@testing-library/user-event')).default.click(screen.getByRole('button', { name: 'Retry' }));
    expect(await screen.findByText('Tournaments Page')).toBeInTheDocument();
  });

  it('enforces role-based redirects for organizer, admin, scorer, and mustChangePassword', async () => {
    // mustChangePassword -> /change-password
    fetchMock.mockResolvedValueOnce(
      new Response(JSON.stringify({ username: 'o1', roles: ['ORGANIZER'], mustChangePassword: true }), { status: 200 }),
    );
    renderWithProviders(<App />, { route: '/' });
    expect(await screen.findByText('ChangePw Page')).toBeInTheDocument();

    // SCORER visiting /admin -> /scorer
    fetchMock.mockResolvedValueOnce(
      new Response(JSON.stringify({ username: 's1', roles: ['SCORER'], mustChangePassword: false }), { status: 200 }),
    );
    renderWithProviders(<App />, { route: '/admin' });
    expect(await screen.findByText('Scorer Page')).toBeInTheDocument();

    // ORGANIZER visiting /admin -> /
    fetchMock.mockResolvedValueOnce(
      new Response(JSON.stringify({ username: 'o1', roles: ['ORGANIZER'], mustChangePassword: false }), { status: 200 }),
    );
    renderWithProviders(<App />, { route: '/admin' });
    expect(await screen.findByText('Tournaments Page')).toBeInTheDocument();

    // PLATFORM_ADMIN visiting /scorer -> /admin
    fetchMock.mockResolvedValueOnce(
      new Response(JSON.stringify({ username: 'a1', roles: ['PLATFORM_ADMIN'], mustChangePassword: false }), { status: 200 }),
    );
    renderWithProviders(<App />, { route: '/scorer' });
    expect(await screen.findByText('Admin Page')).toBeInTheDocument();

    // ORGANIZER visiting /scorer -> /
    fetchMock.mockResolvedValueOnce(
      new Response(JSON.stringify({ username: 'o1', roles: ['ORGANIZER'], mustChangePassword: false }), { status: 200 }),
    );
    renderWithProviders(<App />, { route: '/scorer' });
    expect(await screen.findByText('Tournaments Page')).toBeInTheDocument();

    // SCORER visiting /scorer -> Scorer Page
    fetchMock.mockResolvedValueOnce(
      new Response(JSON.stringify({ username: 's1', roles: ['SCORER'], mustChangePassword: false }), { status: 200 }),
    );
    renderWithProviders(<App />, { route: '/scorer' });
    expect(await screen.findByText('Scorer Page')).toBeInTheDocument();
  });

  it('renders public viewer entry and 404 fallback and ErrorBoundary', async () => {
    renderWithProviders(<App />, { route: '/v' });
    expect(await screen.findByText('Viewer Entry')).toBeInTheDocument();

    renderWithProviders(<App />, { route: '/unknown-route-xyz' });
    expect(await screen.findByText('Page not found')).toBeInTheDocument();

    const spy = vi.spyOn(console, 'error').mockImplementation(() => {});
    throwOnTournaments = true;
    fetchMock.mockResolvedValueOnce(
      new Response(JSON.stringify({ username: 'o1', roles: ['ORGANIZER'], mustChangePassword: false }), { status: 200 }),
    );
    renderWithProviders(<App />, { route: '/' });
    expect(await screen.findByText('Something went wrong')).toBeInTheDocument();
    spy.mockRestore();
  });
});
