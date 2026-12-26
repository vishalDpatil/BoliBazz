import { screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { renderWithProviders } from '../../test/testUtils';
import { AdminPage } from './AdminPage';

describe('AdminPage', () => {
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

  it('renders organizers, reset requests, and tournaments, and handles admin actions', async () => {
    const organizers = [
      { id: 'u0', username: 'admin', displayName: 'Admin', platformAdmin: true, status: 'ACTIVE', tournaments: 0 },
      { id: 'u1', username: 'org1', displayName: 'Org One', platformAdmin: false, status: 'ACTIVE', tournaments: 2 },
      { id: 'u2', username: 'org2', displayName: 'Org Two', platformAdmin: false, status: 'DISABLED', tournaments: 0 },
    ];
    const resets = [
      { id: 'r1', username: 'org1', displayName: 'Org One', createdAt: '2026-12-20T10:00:00Z' },
    ];
    const tournaments = [
      { id: 't1', name: 'Diwali Cup', ownerUsername: 'org1', stage: 'SETUP', status: 'ACTIVE', createdAt: '2026-12-20T10:00:00Z' },
    ];

    fetchMock.mockImplementation(async (url: string, init?: RequestInit) => {
      if (url === '/api/v1/admin/organizers' && (!init?.method || init.method === 'GET')) {
        return new Response(JSON.stringify(organizers), { status: 200 });
      }
      if (url === '/api/v1/admin/password-reset-requests') {
        return new Response(JSON.stringify(resets), { status: 200 });
      }
      if (url === '/api/v1/admin/tournaments') {
        return new Response(JSON.stringify(tournaments), { status: 200 });
      }
      if (url === '/api/v1/admin/password-reset-requests/r1/reset') {
        return new Response(JSON.stringify({ purpose: 'RESET', username: 'org1', path: '/set-password?token=r1', expiresAt: '2026-12-21T00:00:00Z' }), { status: 200 });
      }
      if (url === '/api/v1/admin/organizers' && init?.method === 'POST') {
        return new Response(JSON.stringify({ purpose: 'SETUP', username: 'org3', path: '/set-password?token=s3', expiresAt: '2026-12-21T00:00:00Z' }), { status: 201 });
      }
      if (url === '/api/v1/admin/organizers/u1/reset-password') {
        return new Response(JSON.stringify({ purpose: 'RESET', username: 'org1', path: '/set-password?token=r2', expiresAt: '2026-12-21T00:00:00Z' }), { status: 200 });
      }
      if (url === '/api/v1/admin/password-reset-requests/r1/dismiss' || url === '/api/v1/admin/organizers/u1/disable' || url === '/api/v1/admin/organizers/u2/enable') {
        return new Response(null, { status: 204 });
      }
      if (url === '/api/v1/admin/tournaments/t1/delete') {
        return new Response(JSON.stringify({ exportFile: 'exp.zip', backupFile: 'bak.sql' }), { status: 200 });
      }
      return new Response('{}', { status: 200 });
    });

    vi.spyOn(window, 'confirm').mockReturnValue(true);
    vi.spyOn(window, 'prompt').mockReturnValueOnce('Diwali Cup').mockReturnValueOnce('cleanup');
    const alertSpy = vi.spyOn(window, 'alert').mockImplementation(() => {});
    Element.prototype.scrollIntoView = vi.fn();

    renderWithProviders(<AdminPage />);

    expect((await screen.findAllByText('Org One')).length).toBeGreaterThan(0);
    expect(screen.getByText('Diwali Cup')).toBeInTheDocument();

    // Generate reset link from request
    await userEvent.click(screen.getByRole('button', { name: 'Generate reset link' }));
    expect(await screen.findByRole('dialog', { name: 'Reset link' })).toBeInTheDocument();
    await userEvent.click(screen.getByRole('button', { name: 'Done' }));

    // Disable & enable & reset password
    await userEvent.click(screen.getByRole('button', { name: 'Disable' }));
    await userEvent.click(screen.getByRole('button', { name: 'Enable' }));
    await userEvent.click(screen.getAllByRole('button', { name: 'Reset password' })[0]);
    await userEvent.click(screen.getByRole('button', { name: 'Dismiss' }));

    // Create organizer
    await userEvent.type(screen.getByLabelText('Username'), 'org3');
    await userEvent.type(screen.getByLabelText('Name'), 'Org Three');
    await userEvent.type(screen.getByLabelText('Phone (private, optional)'), '9999999999');
    await userEvent.click(screen.getByRole('button', { name: 'Create organizer & get setup link' }));
    expect(await screen.findByRole('dialog', { name: 'Setup link' })).toBeInTheDocument();

    // Permanent delete tournament
    await userEvent.click(screen.getByRole('button', { name: 'Delete permanently' }));
    await waitFor(() => expect(alertSpy).toHaveBeenCalledWith(expect.stringContaining('exp.zip')));
  });

  it('shows empty and error states', async () => {
    fetchMock.mockImplementation(async () => new Response(JSON.stringify({ detail: 'Forbidden' }), { status: 403 }));
    renderWithProviders(<AdminPage />);
    expect(await screen.findByText('Forbidden')).toBeInTheDocument();
  });
});
