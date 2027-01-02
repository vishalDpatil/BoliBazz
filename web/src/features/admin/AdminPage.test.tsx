import { screen, within } from '@testing-library/react';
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

  it('renders organizers, reset requests, and tournaments, and handles admin actions with custom dialogs', async () => {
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
      { id: 't2', name: 'Summer League', ownerUsername: 'org2', stage: 'AUCTION', status: 'ACTIVE', createdAt: '2026-12-21T10:00:00Z' },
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

    Element.prototype.scrollIntoView = vi.fn();

    renderWithProviders(<AdminPage />);

    expect((await screen.findAllByText('Org One')).length).toBeGreaterThan(0);
    expect(screen.getByText('Diwali Cup')).toBeInTheDocument();

    // Filter organizers and tournaments
    await userEvent.type(screen.getByLabelText('Search organizers'), 'org2');
    expect(screen.queryByText('Admin')).not.toBeInTheDocument();
    await userEvent.clear(screen.getByLabelText('Search organizers'));

    await userEvent.type(screen.getByLabelText('Search tournaments'), 'Summer');
    expect(screen.queryByText('Diwali Cup')).not.toBeInTheDocument();
    await userEvent.clear(screen.getByLabelText('Search tournaments'));

    // Filter organizers by status pills
    const organizersSection = document.getElementById('organizers')!;
    await userEvent.click(within(organizersSection).getByRole('button', { name: 'Disabled' }));
    expect(within(organizersSection).queryByText('Org One')).not.toBeInTheDocument();
    expect(within(organizersSection).getByText('Org Two')).toBeInTheDocument();
    await userEvent.click(within(organizersSection).getByRole('button', { name: 'All' }));

    // Generate reset link from request
    await userEvent.click(screen.getByRole('button', { name: 'Generate reset link' }));
    expect(await screen.findByRole('dialog', { name: 'Reset link' })).toBeInTheDocument();
    await userEvent.click(screen.getByRole('button', { name: 'Done' }));
    expect(screen.getByText('Reset link generated for @org1.')).toBeInTheDocument();

    // Disable (custom confirm modal) & enable
    await userEvent.click(screen.getByRole('button', { name: 'Disable' }));
    const disableDialog = await screen.findByRole('dialog', { name: 'Disable organizer?' });
    await userEvent.click(within(disableDialog).getByRole('button', { name: 'Disable' }));
    expect(await screen.findByText('Disabled @org1.')).toBeInTheDocument();
    await userEvent.click(screen.getByRole('button', { name: 'Enable' }));
    expect(await screen.findByText('Enabled @org2.')).toBeInTheDocument();

    // Reset password (custom confirm modal)
    await userEvent.click(screen.getAllByRole('button', { name: 'Reset password' })[0]);
    const resetDialog = await screen.findByRole('dialog', { name: 'Reset organizer password?' });
    await userEvent.click(within(resetDialog).getByRole('button', { name: 'Reset password' }));
    expect(await screen.findByRole('dialog', { name: 'Reset link' })).toBeInTheDocument();
    await userEvent.click(screen.getByRole('button', { name: 'Done' }));

    // Dismiss reset request (custom confirm modal)
    await userEvent.click(screen.getByRole('button', { name: 'Dismiss' }));
    const dismissDialog = await screen.findByRole('dialog', { name: 'Dismiss reset request?' });
    await userEvent.click(within(dismissDialog).getByRole('button', { name: 'Dismiss' }));

    // Create organizer via modal
    await userEvent.click(screen.getByRole('button', { name: 'Add organizer' }));
    const addDialog = await screen.findByRole('dialog', { name: 'Add an organizer' });
    await userEvent.type(within(addDialog).getByLabelText('Username'), 'org3');
    await userEvent.type(within(addDialog).getByLabelText('Name'), 'Org Three');
    await userEvent.type(within(addDialog).getByLabelText('Phone (private, optional)'), '9999999999');
    await userEvent.click(within(addDialog).getByRole('button', { name: 'Create organizer & get setup link' }));
    expect(await screen.findByRole('dialog', { name: 'Setup link' })).toBeInTheDocument();
    await userEvent.click(screen.getByRole('button', { name: 'Done' }));

    // Permanent delete tournament (custom modal + result modal)
    await userEvent.click(screen.getAllByRole('button', { name: 'Delete' })[0]);
    const deleteDialog = await screen.findByRole('dialog', { name: 'Delete Diwali Cup' });
    await userEvent.type(within(deleteDialog).getByLabelText(/to confirm/i), 'Diwali Cup');
    await userEvent.type(within(deleteDialog).getByLabelText(/Reason/i), 'cleanup');
    await userEvent.click(within(deleteDialog).getByRole('button', { name: 'Delete permanently' }));
    const resultDialog = await screen.findByRole('dialog', { name: 'Tournament deleted' });
    expect(within(resultDialog).getByText('exp.zip')).toBeInTheDocument();
    expect(within(resultDialog).getByText('bak.sql')).toBeInTheDocument();
    await userEvent.click(within(resultDialog).getByRole('button', { name: 'Done' }));
  });

  it('shows empty and error states', async () => {
    fetchMock.mockImplementation(async () => new Response(JSON.stringify({ detail: 'Forbidden' }), { status: 403 }));
    renderWithProviders(<AdminPage />);
    expect(await screen.findByText('Forbidden')).toBeInTheDocument();
  });
});
