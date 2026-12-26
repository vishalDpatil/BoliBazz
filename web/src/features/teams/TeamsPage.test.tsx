import { fireEvent, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { Route, Routes } from 'react-router-dom';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { renderWithProviders } from '../../test/testUtils';
import { TeamsPage } from './TeamsPage';

describe('TeamsPage', () => {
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

  it('lists teams, edits name/code, uploads oversized & valid logo, and removes logo', async () => {
    const teams = [
      { id: 'tm1', position: 1, name: 'Royal Kings', shortCode: 'RK', logoUrl: '/rk.png', version: 3 },
      { id: 'tm2', position: 2, name: 'Titans', shortCode: 'TT', logoUrl: null, version: 1 },
    ];
    fetchMock.mockImplementation(async (url: string, init?: RequestInit) => {
      if (url === '/api/v1/tournaments/t1/teams' && (!init?.method || init.method === 'GET')) {
        return new Response(JSON.stringify(teams), { status: 200 });
      }
      if (url === '/api/v1/tournaments/t1/teams/tm2' && init?.method === 'PATCH') {
        return new Response(JSON.stringify({ ...teams[1], name: 'Super Titans', shortCode: 'ST', version: 2 }), { status: 200 });
      }
      if (url === '/api/v1/tournaments/t1/teams/tm2/logo' && init?.method === 'PUT') {
        return new Response(JSON.stringify({ ...teams[1], logoUrl: '/tt.png' }), { status: 200 });
      }
      if (url === '/api/v1/tournaments/t1/teams/tm1/logo' && init?.method === 'DELETE') {
        return new Response(null, { status: 204 });
      }
      return new Response('{}', { status: 200 });
    });

    renderWithProviders(
      <Routes>
        <Route path="/t/:tid/teams" element={<TeamsPage />} />
      </Routes>,
      { route: '/t/t1/teams' },
    );

    expect(await screen.findByText('1/2')).toBeInTheDocument();

    const nameInput = screen.getByLabelText('Team 2 name');
    await userEvent.clear(nameInput);
    await userEvent.type(nameInput, 'Super Titans');
    const codeInput = screen.getAllByLabelText('Code')[1];
    await userEvent.clear(codeInput);
    await userEvent.type(codeInput, 'st12');
    expect((codeInput as HTMLInputElement).value).toBe('ST');

    await userEvent.click(screen.getAllByRole('button', { name: 'Save' })[1]);
    expect(fetchMock).toHaveBeenCalledWith(
      '/api/v1/tournaments/t1/teams/tm2',
      expect.objectContaining({ method: 'PATCH' }),
    );

    // Oversized file guard
    const bigFile = new File([new Uint8Array(6 * 1024 * 1024)], 'big.png', { type: 'image/png' });
    const fileInputs = document.querySelectorAll('input[type="file"]');
    fireEvent.change(fileInputs[1], { target: { files: [bigFile] } });
    expect(await screen.findByRole('alert')).toHaveTextContent('bigger than 5 MB');

    // Valid upload
    const okFile = new File(['ok'], 'logo.png', { type: 'image/png' });
    fireEvent.change(fileInputs[1], { target: { files: [okFile] } });

    // Remove logo
    await userEvent.click(screen.getByRole('button', { name: 'Remove logo' }));
    expect(fetchMock).toHaveBeenCalledWith('/api/v1/tournaments/t1/teams/tm1/logo', expect.objectContaining({ method: 'DELETE' }));
  });

  it('shows error messages when save, logo upload, or logo removal fails', async () => {
    const teams = [
      { id: 'tm1', position: 1, name: 'Royal Kings', shortCode: 'RK', logoUrl: '/rk.png', version: 3 },
    ];
    fetchMock.mockImplementation(async (url: string, init?: RequestInit) => {
      if (url === '/api/v1/tournaments/t1/teams' && (!init?.method || init.method === 'GET')) {
        return new Response(JSON.stringify(teams), { status: 200 });
      }
      if (url === '/api/v1/tournaments/t1/teams/tm1' && init?.method === 'PATCH') {
        return new Response(JSON.stringify({ detail: 'Duplicate name' }), { status: 400 });
      }
      if (url === '/api/v1/tournaments/t1/teams/tm1/logo' && init?.method === 'PUT') {
        return new Response(JSON.stringify({ detail: 'Invalid image' }), { status: 400 });
      }
      if (url === '/api/v1/tournaments/t1/teams/tm1/logo' && init?.method === 'DELETE') {
        return new Response(JSON.stringify({ detail: 'Cannot remove' }), { status: 400 });
      }
      return new Response('{}', { status: 200 });
    });

    renderWithProviders(
      <Routes>
        <Route path="/t/:tid/teams" element={<TeamsPage />} />
      </Routes>,
      { route: '/t/t1/teams' },
    );

    const nameInput = await screen.findByLabelText('Team 1 name');
    await userEvent.clear(nameInput);
    await userEvent.type(nameInput, 'Kings');
    await userEvent.click(screen.getByRole('button', { name: 'Save' }));
    expect(await screen.findByRole('alert')).toHaveTextContent('Duplicate name');

    const okFile = new File(['ok'], 'logo.png', { type: 'image/png' });
    const fileInput = document.querySelector('input[type="file"]')!;
    fireEvent.change(fileInput, { target: { files: [okFile] } });
    expect(await screen.findByRole('alert')).toHaveTextContent('Invalid image');

    await userEvent.click(screen.getByRole('button', { name: 'Remove logo' }));
    expect(await screen.findByRole('alert')).toHaveTextContent('Cannot remove');
  });
});
