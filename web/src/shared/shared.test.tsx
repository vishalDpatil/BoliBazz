import { act, fireEvent, renderHook, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { ApiError } from '../api';
import { renderWithProviders } from '../test/testUtils';
import { copyText } from './copyText';
import { FORMAT_LABEL, ROLE_LABEL } from './labels';
import { ActionLinkDialog, BrandMark, SignOutButton, TeamBadge, TempPassword } from './ui/components';
import { useAction } from './useAction';

const navigateMock = vi.fn();
vi.mock('react-router-dom', async () => {
  const actual = await vi.importActual<typeof import('react-router-dom')>('react-router-dom');
  return { ...actual, useNavigate: () => navigateMock };
});

describe('shared utilities and UI components', () => {
  beforeEach(() => {
    navigateMock.mockReset();
  });

  afterEach(() => {
    vi.restoreAllMocks();
    vi.unstubAllGlobals();
  });

  it('exposes domain labels', () => {
    expect(ROLE_LABEL.BATSMAN).toBe('Batsman');
    expect(ROLE_LABEL.BOWLER).toBe('Bowler');
    expect(ROLE_LABEL.ALL_ROUNDER).toBe('All-rounder');
    expect(FORMAT_LABEL.LEAGUE).toBe('League');
    expect(FORMAT_LABEL.KNOCKOUT).toBe('Knockout');
    expect(FORMAT_LABEL.LEAGUE_PLAYOFFS).toBe('League plus playoffs');
  });

  it('copyText uses navigator.clipboard when available and falls back to execCommand', async () => {
    const writeText = vi.fn().mockResolvedValue(undefined);
    vi.stubGlobal('navigator', { clipboard: { writeText } });
    expect(await copyText('hello')).toBe(true);
    expect(writeText).toHaveBeenCalledWith('hello');

    writeText.mockRejectedValueOnce(new Error('denied'));
    const execCommand = vi.fn().mockReturnValue(true);
    document.execCommand = execCommand;
    expect(await copyText('fallback')).toBe(true);
    expect(execCommand).toHaveBeenCalledWith('copy');

    vi.stubGlobal('navigator', {});
    document.execCommand = vi.fn().mockImplementation(() => {
      throw new Error('blocked');
    });
    expect(await copyText('fail')).toBe(false);
  });

  it('useAction tracks busy state, success callback, ApiError, and unknown error', async () => {
    const { result } = renderHook(() => useAction());
    expect(result.current.busy).toBe(false);
    expect(result.current.error).toBeNull();

    const onOk = vi.fn();
    await act(async () => {
      const res = await result.current.run(async () => 42, onOk);
      expect(res).toBe(42);
    });
    expect(onOk).toHaveBeenCalledWith(42);
    expect(result.current.busy).toBe(false);

    await act(async () => {
      const res = await result.current.run(async () => {
        throw new ApiError(409, 'STALE', 'Reload needed');
      });
      expect(res).toBeNull();
    });
    expect(result.current.error).toBe('Reload needed');
    expect(result.current.errorCode).toBe('STALE');

    await act(async () => {
      await result.current.run(async () => {
        throw new Error('network');
      });
    });
    expect(result.current.error).toBe('Something went wrong. Please try again.');
    expect(result.current.errorCode).toBeNull();
  });

  it('renders BrandMark and TeamBadge with or without logo', () => {
    const { rerender } = renderWithProviders(<BrandMark subtitle="Live" />);
    expect(screen.getByText('Live')).toBeInTheDocument();

    rerender(<TeamBadge shortCode="CSK" logoUrl={null} size="sm" />);
    expect(screen.getByText('CSK')).toHaveClass('badge', 'sm');

    rerender(<TeamBadge shortCode="MI" logoUrl="/mi.png" />);
    const img = document.querySelector('img');
    expect(img).toHaveAttribute('src', '/mi.png');
    expect(img).toHaveAttribute('width', '44');
  });

  it('SignOutButton logs out, clears query cache, and navigates to /login even on error', async () => {
    const fetchMock = vi.fn().mockRejectedValueOnce(new Error('offline'));
    vi.stubGlobal('fetch', fetchMock);
    const { queryClient } = renderWithProviders(<SignOutButton />);
    queryClient.setQueryData(['me'], { username: 'org' });

    await userEvent.click(screen.getByRole('button', { name: 'Sign out' }));
    await waitFor(() => expect(navigateMock).toHaveBeenCalledWith('/login'));
    expect(queryClient.getQueryData(['me'])).toBeUndefined();
  });

  it('TempPassword copies credentials and calls onDone', async () => {
    vi.stubGlobal('navigator', { clipboard: { writeText: vi.fn().mockResolvedValue(undefined) } });
    const onDone = vi.fn();
    renderWithProviders(
      <TempPassword creds={{ username: 'scorer1', temporaryPassword: 'temp-pass-123' }} onDone={onDone} />,
    );
    expect(screen.getByRole('dialog', { name: 'Temporary password' })).toBeInTheDocument();
    expect(screen.getByText('temp-pass-123')).toBeInTheDocument();

    await userEvent.click(screen.getByRole('button', { name: 'Copy' }));
    expect(await screen.findByRole('button', { name: 'Copied!' })).toBeInTheDocument();

    await userEvent.click(screen.getByRole('button', { name: 'Done' }));
    expect(onDone).toHaveBeenCalled();
  });

  it('ActionLinkDialog handles setup/reset links, copying, copy failure, and requires Done to close', async () => {
    const writeText = vi.fn().mockResolvedValueOnce(undefined).mockRejectedValueOnce(new Error('no'));
    vi.stubGlobal('navigator', { clipboard: { writeText } });
    document.execCommand = vi.fn().mockReturnValue(false);

    const onDone = vi.fn();
    renderWithProviders(
      <ActionLinkDialog
        link={{ id: 'al1', purpose: 'SETUP', username: 'org1', path: '/set-password?token=abc', expiresAt: '2026-12-26T00:00:00Z' }}
        onDone={onDone}
      />,
    );
    expect(screen.getByRole('dialog', { name: 'Setup link' })).toBeInTheDocument();

    const urlInput = screen.getByLabelText('One-time setup URL') as HTMLInputElement;
    urlInput.focus();
    expect(urlInput.value).toContain('/set-password?token=abc');

    await userEvent.click(screen.getByRole('button', { name: 'Copy link' }));
    expect(await screen.findByRole('button', { name: 'Link copied!' })).toBeInTheDocument();

    await userEvent.click(screen.getByRole('button', { name: 'Copy message' }));
    expect(await screen.findByRole('button', { name: 'Copy failed' })).toBeInTheDocument();

    fireEvent.keyDown(window, { key: 'Escape' });
    expect(onDone).not.toHaveBeenCalled();

    await userEvent.click(screen.getByRole('button', { name: 'Done' }));
    expect(onDone).toHaveBeenCalledTimes(1);
  });
});
