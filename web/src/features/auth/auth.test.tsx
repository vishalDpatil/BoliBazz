import { screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { Route, Routes } from 'react-router-dom';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { renderWithProviders } from '../../test/testUtils';
import { ChangePasswordPage } from './ChangePasswordPage';
import { ForgotPasswordPage } from './ForgotPasswordPage';
import { LoginPage } from './LoginPage';
import { validatePasswordClient } from './passwordPolicy';
import { SetPasswordPage } from './SetPasswordPage';

const navigateMock = vi.fn();
vi.mock('react-router-dom', async () => {
  const actual = await vi.importActual<typeof import('react-router-dom')>('react-router-dom');
  return { ...actual, useNavigate: () => navigateMock };
});

describe('auth feature', () => {
  const fetchMock = vi.fn();

  beforeEach(() => {
    navigateMock.mockReset();
    fetchMock.mockReset();
    vi.stubGlobal('fetch', fetchMock);
    document.cookie = 'XSRF-TOKEN=xsrf-1; path=/';
  });

  afterEach(() => {
    vi.unstubAllGlobals();
    vi.restoreAllMocks();
  });

  it('validates password policy rules', () => {
    expect(validatePasswordClient('short')).toEqual({ valid: false, label: '5 of at least 10 characters' });
    expect(validatePasswordClient('a'.repeat(73))).toEqual({ valid: false, label: 'Password must be at most 72 bytes' });
    expect(validatePasswordClient('ababababab')).toEqual({ valid: false, label: 'Use at least 3 different characters' });
    expect(validatePasswordClient('myusername123', { username: 'username' })).toEqual({
      valid: false,
      label: 'Cannot contain your username (username)',
    });
    expect(validatePasswordClient('cricket1234')).toEqual({
      valid: false,
      label: 'Too easy to guess — try a short phrase',
    });
    expect(validatePasswordClient('valid-phrase-1', { currentPassword: 'valid-phrase-1' })).toEqual({
      valid: false,
      label: 'Must differ from your current password',
    });
    expect(validatePasswordClient('sunny-cricket-pitch')).toEqual({ valid: true, label: '19 characters' });
  });

  it('LoginPage signs in organizer, platform admin, scorer, toggles password visibility, and shows errors', async () => {
    fetchMock.mockResolvedValueOnce(
      new Response(JSON.stringify({ user: { username: 'org1', roles: ['ORGANIZER'], mustChangePassword: false }, mustChangePassword: false }), { status: 200 }),
    );
    renderWithProviders(<LoginPage />, {
      routerProps: { initialEntries: [{ pathname: '/login', state: { notice: 'Updated!', from: '/t/t1/setup' } }] },
    });

    expect(screen.getByRole('status')).toHaveTextContent('Updated!');
    const pwInput = screen.getByLabelText('Password') as HTMLInputElement;
    expect(pwInput.type).toBe('password');
    await userEvent.click(screen.getByRole('button', { name: 'Show' }));
    expect(pwInput.type).toBe('text');

    await userEvent.type(screen.getByLabelText('Username'), 'org1');
    await userEvent.type(pwInput, 'strong-pass-1');
    await userEvent.click(screen.getByRole('button', { name: 'Sign in' }));
    await waitFor(() => expect(navigateMock).toHaveBeenCalledWith('/t/t1/setup'));

    // Scorer login path + error path
    await userEvent.click(screen.getByRole('button', { name: "I'm a scorer" }));
    fetchMock.mockResolvedValueOnce(
      new Response(JSON.stringify({ mustChangePassword: true }), { status: 200 }),
    );
    await userEvent.click(screen.getByRole('button', { name: 'Sign in' }));
    await waitFor(() => expect(navigateMock).toHaveBeenCalledWith('/change-password'));

    // Admin login path
    await userEvent.click(screen.getByRole('button', { name: 'Organizer / Admin' }));
    fetchMock.mockResolvedValueOnce(
      new Response(JSON.stringify({ user: { username: 'admin', roles: ['PLATFORM_ADMIN'], mustChangePassword: false }, mustChangePassword: false }), { status: 200 }),
    );
    await userEvent.click(screen.getByRole('button', { name: 'Sign in' }));
    await waitFor(() => expect(navigateMock).toHaveBeenCalledWith('/admin'));

    // Error state
    fetchMock.mockResolvedValueOnce(
      new Response(JSON.stringify({ code: 'BAD_CREDS', detail: 'Invalid username or password' }), { status: 401 }),
    );
    await userEvent.click(screen.getByRole('button', { name: 'Sign in' }));
    expect(await screen.findByRole('alert')).toHaveTextContent('Invalid username or password');
  });

  it('ForgotPasswordPage submits username and handles errors', async () => {
    fetchMock.mockResolvedValueOnce(
      new Response(JSON.stringify({ message: 'Reset request sent to admin.' }), { status: 200 }),
    );
    renderWithProviders(<ForgotPasswordPage />);
    await userEvent.type(screen.getByLabelText('Username'), 'org1');
    await userEvent.click(screen.getByRole('button', { name: 'Request reset' }));
    expect(await screen.findByRole('status')).toHaveTextContent('Reset request sent to admin.');

    // Error case
    renderWithProviders(<ForgotPasswordPage />);
    fetchMock.mockRejectedValueOnce(new Error('network'));
    await userEvent.type(screen.getByLabelText('Username'), 'org2');
    await userEvent.click(screen.getByRole('button', { name: 'Request reset' }));
    expect(await screen.findByRole('alert')).toHaveTextContent('Could not send reset request. Try again.');
  });

  it('SetPasswordPage handles missing token, invalid token, and valid token submission', async () => {
    renderWithProviders(<SetPasswordPage />, { route: '/set-password' });
    expect(await screen.findByRole('alert')).toHaveTextContent('This link is invalid');

    fetchMock.mockResolvedValueOnce(
      new Response(JSON.stringify({ username: 'org1', purpose: 'SETUP' }), { status: 200 }),
    );
    renderWithProviders(<SetPasswordPage />, { route: '/set-password?token=tok123' });
    expect(await screen.findByText('Set up your password')).toBeInTheDocument();

    await userEvent.type(screen.getByLabelText('New password'), 'sunny-cricket-1');
    await userEvent.type(screen.getByLabelText('Confirm password'), 'sunny-cricket-2');
    expect(screen.getByText('Passwords do not match.')).toBeInTheDocument();

    await userEvent.clear(screen.getByLabelText('Confirm password'));
    await userEvent.type(screen.getByLabelText('Confirm password'), 'sunny-cricket-1');

    fetchMock.mockResolvedValueOnce(new Response(null, { status: 204 }));
    await userEvent.click(screen.getByRole('button', { name: 'Save password' }));
    await waitFor(() =>
      expect(navigateMock).toHaveBeenCalledWith('/login', {
        replace: true,
        state: { notice: 'Password updated. You can sign in now.' },
      }),
    );
  });

  it('ChangePasswordPage handles auth states, validation, and password change', async () => {
    // 401 -> redirects to /login
    fetchMock.mockResolvedValueOnce(new Response(JSON.stringify({ detail: 'No' }), { status: 401 }));
    renderWithProviders(
      <Routes>
        <Route path="/change-password" element={<ChangePasswordPage />} />
        <Route path="/login" element={<div>Login Target</div>} />
      </Routes>,
      { route: '/change-password' },
    );
    expect(await screen.findByText('Login Target')).toBeInTheDocument();

    // Error state with Retry
    fetchMock.mockRejectedValueOnce(new Error('down'));
    renderWithProviders(<ChangePasswordPage />);
    expect(await screen.findByRole('alert')).toHaveTextContent('Could not reach the server');

    // Authenticated forced change
    fetchMock.mockResolvedValueOnce(
      new Response(JSON.stringify({ username: 'scorer1', roles: ['SCORER'], mustChangePassword: true }), { status: 200 }),
    );
    renderWithProviders(<ChangePasswordPage />);
    expect(await screen.findByText('Set your password')).toBeInTheDocument();
    await userEvent.type(screen.getByLabelText('Current (temporary) password'), 'temp-pass-1');
    await userEvent.type(screen.getByLabelText('New password'), 'better-pass-1');
    await userEvent.type(screen.getByLabelText('Confirm password'), 'better-pass-1');

    fetchMock
      .mockResolvedValueOnce(new Response(null, { status: 204 }))
      .mockResolvedValueOnce(new Response(JSON.stringify({ username: 'scorer1', roles: ['SCORER'], mustChangePassword: false }), { status: 200 }));
    await userEvent.click(screen.getByRole('button', { name: 'Save password' }));
    await waitFor(() => expect(navigateMock).toHaveBeenCalledWith('/scorer'));
  });
});
