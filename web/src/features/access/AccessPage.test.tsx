import { screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { Route, Routes } from 'react-router-dom';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { renderWithProviders } from '../../test/testUtils';
import { AccessPage } from './AccessPage';

describe('AccessPage', () => {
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

  it('displays viewer code, registration link, and manages scorer lifecycle', async () => {
    vi.stubGlobal('navigator', { clipboard: { writeText: vi.fn().mockResolvedValue(undefined) } });
    vi.spyOn(window, 'confirm').mockReturnValue(true);

    let accessData: any = {
      viewerCode: 'ABCD1234',
      registrationUrl: 'http://localhost/r/tok1',
      scorer: null,
    };

    fetchMock.mockImplementation(async (url: string, init?: RequestInit) => {
      if (url === '/api/v1/tournaments/t1/access' && (!init?.method || init.method === 'GET')) {
        return new Response(JSON.stringify(accessData), { status: 200 });
      }
      if (url === '/api/v1/tournaments/t1/access/viewer-code/regenerate') {
        accessData = { ...accessData, viewerCode: 'WXYZ9999' };
        return new Response(JSON.stringify(accessData), { status: 200 });
      }
      if (url === '/api/v1/tournaments/t1/access/scorer') {
        accessData = { ...accessData, scorer: { username: 'scorer_t1', status: 'ACTIVE' } };
        return new Response(JSON.stringify({ username: 'scorer_t1', temporaryPassword: 'temp-pw-99' }), { status: 200 });
      }
      if (url === '/api/v1/tournaments/t1/access/scorer/reset-password') {
        return new Response(JSON.stringify({ username: 'scorer_t1', temporaryPassword: 'temp-pw-100' }), { status: 200 });
      }
      if (url === '/api/v1/tournaments/t1/access/scorer/disable') {
        accessData = { ...accessData, scorer: { username: 'scorer_t1', status: 'DISABLED' } };
        return new Response(JSON.stringify(accessData), { status: 200 });
      }
      if (url === '/api/v1/tournaments/t1/access/scorer/enable') {
        accessData = { ...accessData, scorer: { username: 'scorer_t1', status: 'ACTIVE' } };
        return new Response(JSON.stringify(accessData), { status: 200 });
      }
      return new Response('{}', { status: 200 });
    });

    renderWithProviders(
      <Routes>
        <Route path="/t/:tid/access" element={<AccessPage />} />
      </Routes>,
      { route: '/t/t1/access' },
    );

    expect(await screen.findByText('ABCD1234')).toBeInTheDocument();
    await userEvent.click(screen.getByRole('button', { name: 'Copy viewer link' }));
    expect(await screen.findByRole('button', { name: 'Viewer link copied!' })).toBeInTheDocument();
    await userEvent.click(screen.getByRole('button', { name: 'Copy code only' }));
    await userEvent.click(screen.getByRole('button', { name: 'Copy player link' }));

    await userEvent.click(screen.getByRole('button', { name: 'Make a new code' }));
    expect(await screen.findByText('WXYZ9999')).toBeInTheDocument();

    // Create scorer
    await userEvent.click(screen.getByRole('button', { name: 'Create scorer login' }));
    expect(await screen.findByRole('dialog', { name: 'Temporary password' })).toBeInTheDocument();
    await userEvent.click(screen.getByRole('button', { name: 'Done' }));

    // Copy username, reset password, disable & enable scorer
    await userEvent.click(screen.getByRole('button', { name: 'Copy username' }));
    await userEvent.click(screen.getByRole('button', { name: 'Reset password' }));
    await userEvent.click(screen.getByRole('button', { name: 'Disable' }));
    expect(await screen.findByRole('button', { name: 'Enable' })).toBeInTheDocument();
    await userEvent.click(screen.getByRole('button', { name: 'Enable' }));
    expect(await screen.findByRole('button', { name: 'Disable' })).toBeInTheDocument();

    // Error state on regenerate
    fetchMock.mockImplementationOnce(async () => new Response(JSON.stringify({ detail: 'Cannot regenerate' }), { status: 400 }));
    await userEvent.click(screen.getByRole('button', { name: 'Make a new code' }));
    expect(await screen.findByRole('alert')).toHaveTextContent('Cannot regenerate');
  });

  it('shows error when copy fails and when scorer action fails, and respects cancel', async () => {
    vi.stubGlobal('navigator', { clipboard: { writeText: vi.fn().mockRejectedValue(new Error('denied')) } });
    const confirmSpy = vi.spyOn(window, 'confirm').mockReturnValue(false);

    fetchMock.mockImplementation(async (url: string, init?: RequestInit) => {
      if (url === '/api/v1/tournaments/t1/access' && (!init?.method || init.method === 'GET')) {
        return new Response(JSON.stringify({
          viewerCode: 'ABCD1234',
          registrationUrl: 'http://localhost/r/tok1',
          scorer: { username: 'scorer_t1', status: 'ACTIVE' },
        }), { status: 200 });
      }
      if (url === '/api/v1/tournaments/t1/access/scorer/disable') {
        return new Response(JSON.stringify({ detail: 'Disable failed' }), { status: 400 });
      }
      return new Response('{}', { status: 200 });
    });

    renderWithProviders(
      <Routes>
        <Route path="/t/:tid/access" element={<AccessPage />} />
      </Routes>,
      { route: '/t/t1/access' },
    );

    expect(await screen.findByText('ABCD1234')).toBeInTheDocument();
    await userEvent.click(screen.getByRole('button', { name: 'Copy viewer link' }));
    expect(await screen.findByRole('alert')).toHaveTextContent('Could not copy automatically');

    // Cancel confirm does not call API
    await userEvent.click(screen.getByRole('button', { name: 'Disable' }));
    expect(fetchMock).not.toHaveBeenCalledWith('/api/v1/tournaments/t1/access/scorer/disable', expect.anything());

    // Confirm triggers API error
    confirmSpy.mockReturnValue(true);
    await userEvent.click(screen.getByRole('button', { name: 'Disable' }));
    expect(await screen.findByRole('alert')).toHaveTextContent('Disable failed');
  });
});
